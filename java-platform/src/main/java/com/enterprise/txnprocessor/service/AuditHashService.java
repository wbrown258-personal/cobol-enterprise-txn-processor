package com.enterprise.txnprocessor.service;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.fixedwidth.CobolFormatting;
import jakarta.annotation.PostConstruct;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * Computes audit trail chain hashes.
 *
 * Legacy mode replicates the exact COBOL hash formula from TXNVAL00/TXNPRC00/LEDGR00/RECON00/REGRPT00/AUDIT00:
 *   MOD(sequenceNum * 2654435761 + txnSequence * 40503, 9999999999) (10 zero-padded digits)
 *   + prevHash.substring(0, 6)
 *
 * NOTE: The legacy COBOL hash is a trivially forgeable non-cryptographic checksum preserved
 * strictly for golden-file parity. When {@code pipeline.audit.hmac-enabled=true}, a real
 * HMAC-SHA256 chain is also computed and verified over the full audit payload.
 */
@Service
public class AuditHashService {

    public static final String GENESIS_HASH = "0000000000000000";
    private static final BigInteger MULT_SEQ = BigInteger.valueOf(2654435761L);
    private static final BigInteger MULT_TXN = BigInteger.valueOf(40503L);
    private static final BigInteger MODULUS = BigInteger.valueOf(9999999999L);

    private final PipelineProperties properties;

    public AuditHashService(PipelineProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void validateConfiguration() {
        if (properties.getAudit().isHmacEnabled()
                && (properties.getAudit().getHmacSecret() == null || properties.getAudit().getHmacSecret().isBlank())) {
            throw new IllegalStateException(
                    "pipeline.audit.hmac-secret must be configured when pipeline.audit.hmac-enabled is true");
        }
    }

    /**
     * Exact COBOL 8500-COMPUTE-HASH parity formula (non-cryptographic; see MIGRATION.md).
     */
    public String computeLegacyHash(long sequenceNum, long txnSequence, String prevHash) {
        BigInteger value = BigInteger.valueOf(sequenceNum).multiply(MULT_SEQ)
                .add(BigInteger.valueOf(txnSequence).multiply(MULT_TXN))
                .mod(MODULUS);
        String first10 = CobolFormatting.formatUnsignedLong(value.longValue(), 10);
        String prevPrefix = CobolFormatting.padRight(prevHash, 16).substring(0, 6);
        return first10 + prevPrefix;
    }

    public boolean isHmacEnabled() {
        return properties.getAudit().isHmacEnabled();
    }

    /**
     * Cryptographic HMAC-SHA256 chain over full audit fields + previous HMAC.
     */
    public String computeHmacChain(
            long sequenceNum,
            String programId,
            String actionCode,
            long txnSequence,
            String accountNum,
            String amount,
            String prevHmac
    ) {
        String secret = properties.getAudit().getHmacSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "pipeline.audit.hmac-secret must be configured when pipeline.audit.hmac-enabled is true");
        }
        String payload = sequenceNum + "|" + programId + "|" + actionCode + "|"
                + txnSequence + "|" + accountNum + "|" + amount + "|" + (prevHmac == null ? "" : prevHmac);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec key = new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 audit hash", e);
        }
    }
}
