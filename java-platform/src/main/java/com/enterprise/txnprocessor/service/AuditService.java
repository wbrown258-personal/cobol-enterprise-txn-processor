package com.enterprise.txnprocessor.service;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.repository.AuditRepository;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 6: Audit Trail Consolidation & Integrity Verification (replaces AUDIT00.cbl).
 *
 * Consolidates the 5 per-program audit trails into the MASTER trail, rebuilds the hash
 * chain, verifies the rebuilt chain, and returns RC=12 if any breaks are detected.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    public static final String PROGRAM_ID = "AUDIT00";
    public static final String MASTER_STAGE = "MASTER";
    private static final List<String> SOURCE_STAGES = List.of(
            "TXNVAL00", "TXNPRC00", "LEDGR00", "RECON00", "REGRPT00"
    );

    private final AuditRepository auditRepository;
    private final AuditHashService auditHashService;

    public AuditService(AuditRepository auditRepository, AuditHashService auditHashService) {
        this.auditRepository = auditRepository;
        this.auditHashService = auditHashService;
    }

    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime) {
        Map<String, Long> stageCounts = new LinkedHashMap<>();
        long masterSeq = 0;
        String prevHash = AuditHashService.GENESIS_HASH;
        String prevHmac = "";

        for (String stage : SOURCE_STAGES) {
            List<AuditEntity> stageRecords = auditRepository
                    .findByBatchRunIdAndStageOrderBySequenceNumAsc(batchRunId, stage);
            if (stageRecords.isEmpty()) {
                log.warn("AUDIT00: Source audit trail for {} is missing/empty; continuing", stage);
                stageCounts.put(stage, 0L);
                continue;
            }
            long count = 0;
            for (AuditEntity src : stageRecords) {
                count++;
                masterSeq++;
                AuditEntity master = new AuditEntity();
                master.setBatchRunId(batchRunId);
                master.setStage(MASTER_STAGE);
                master.setSequenceNum(masterSeq);
                master.setDate(src.getDate());
                master.setTime(src.getTime());
                master.setProgramId(src.getProgramId());
                master.setActionCode(src.getActionCode());
                master.setTxnSequence(src.getTxnSequence());
                master.setAccountNum(src.getAccountNum());
                master.setAmount(src.getAmount());
                master.setBeforeBalance(src.getBeforeBalance());
                master.setAfterBalance(src.getAfterBalance());
                master.setOperatorId(src.getOperatorId());
                master.setDescription(src.getDescription());
                master.setPrevHash(prevHash);
                master.setCurrHash(auditHashService.computeLegacyHash(masterSeq, src.getTxnSequence(), prevHash));
                master.setChainStatus(masterSeq == 1 ? "F" : "V");
                if (auditHashService.isHmacEnabled()) {
                    master.setHmacHash(auditHashService.computeHmacChain(
                            masterSeq, src.getProgramId(), src.getActionCode(), src.getTxnSequence(),
                            src.getAccountNum(), src.getAmount().toPlainString(), prevHmac));
                    prevHmac = master.getHmacHash();
                }
                prevHash = master.getCurrHash();
                auditRepository.save(master);
            }
            stageCounts.put(stage, count);
        }
        auditRepository.flush();

        // Re-read master trail and verify hash chain
        List<AuditEntity> masterRecords = auditRepository
                .findByBatchRunIdAndStageOrderBySequenceNumAsc(batchRunId, MASTER_STAGE);
        return verifyAndReport(runDate, runTime, stageCounts, masterRecords);
    }

    /**
     * Verifies an existing MASTER audit chain (also used directly in tamper-detection tests).
     */
    public StepResult verifyMasterChain(String batchRunId, String runDate, String runTime) {
        Map<String, Long> stageCounts = new LinkedHashMap<>();
        for (String stage : SOURCE_STAGES) {
            stageCounts.put(stage, (long) auditRepository
                    .findByBatchRunIdAndStageOrderBySequenceNumAsc(batchRunId, stage).size());
        }
        List<AuditEntity> masterRecords = auditRepository
                .findByBatchRunIdAndStageOrderBySequenceNumAsc(batchRunId, MASTER_STAGE);
        return verifyAndReport(runDate, runTime, stageCounts, masterRecords);
    }

    private StepResult verifyAndReport(
            String runDate, String runTime,
            Map<String, Long> stageCounts, List<AuditEntity> masterRecords
    ) {
        long verifyCount = 0;
        long verifyBreaks = 0;
        String verifyPrevHash = AuditHashService.GENESIS_HASH;
        String verifyPrevHmac = "";

        for (AuditEntity rec : masterRecords) {
            verifyCount++;
            String expectedHash = auditHashService.computeLegacyHash(
                    rec.getSequenceNum(), rec.getTxnSequence(), verifyPrevHash);
            boolean broken = !expectedHash.equals(rec.getCurrHash());

            if (!broken && auditHashService.isHmacEnabled()) {
                String expectedHmac = auditHashService.computeHmacChain(
                        rec.getSequenceNum(), rec.getProgramId(), rec.getActionCode(),
                        rec.getTxnSequence(), rec.getAccountNum(),
                        rec.getAmount().toPlainString(), verifyPrevHmac);
                if (!expectedHmac.equals(rec.getHmacHash())) {
                    broken = true;
                }
            }

            if (broken) {
                verifyBreaks++;
            }
            verifyPrevHash = rec.getCurrHash();
            verifyPrevHmac = rec.getHmacHash() != null ? rec.getHmacHash() : "";
        }

        int chainsVerified = verifyBreaks == 0 ? 1 : 0;
        int chainsBroken = verifyBreaks == 0 ? 0 : 1;
        String report = buildReport(runDate, runTime, stageCounts, masterRecords.size(),
                verifyCount, verifyBreaks, chainsVerified, chainsBroken);

        int rc = verifyBreaks > 0 ? 12 : 0;
        if (rc == 12) {
            log.error("AUDIT00: Audit integrity compromised! breaks={}", verifyBreaks);
        } else {
            log.info("AUDIT00 complete: totalMerged={}, verified={}, breaks=0, rc=0",
                    masterRecords.size(), chainsVerified);
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalRecordsMerged", masterRecords.size());
        metrics.put("chainsVerified", chainsVerified);
        metrics.put("chainsBroken", chainsBroken);
        metrics.put("chainBreaks", verifyBreaks);
        metrics.put("hmacEnabled", auditHashService.isHmacEnabled());
        return new StepResult(PROGRAM_ID, "Audit Trail Consolidation", rc, metrics, report);
    }

    private String buildReport(
            String runDate, String runTime, Map<String, Long> stageCounts,
            long totalMerged, long verifyCount, long verifyBreaks,
            int chainsVerified, int chainsBroken
    ) {
        String sep = "=".repeat(80);
        String dash = "-".repeat(80);
        StringBuilder sb = new StringBuilder();

        sb.append(sep).append('\n');
        sb.append("     ENTERPRISE FINANCIAL SERVICES CORP.").append('\n');
        sb.append("     AUDIT TRAIL INTEGRITY REPORT").append('\n');
        sb.append("     Run Date: ").append(formatDateHyphenated(runDate))
                .append("    Run Time: ").append(formatTimeColon(runTime)).append('\n');
        sb.append(sep).append('\n');

        sb.append("     SECTION 1: AUDIT TRAIL CONSOLIDATION").append('\n');
        sb.append(dash).append('\n');
        sb.append(detailLine("TXNVAL00 records merged:", formatUnsignedLong(stageCounts.getOrDefault("TXNVAL00", 0L), 8))).append('\n');
        sb.append(detailLine("TXNPRC00 records merged:", formatUnsignedLong(stageCounts.getOrDefault("TXNPRC00", 0L), 8))).append('\n');
        sb.append(detailLine("LEDGR00  records merged:", formatUnsignedLong(stageCounts.getOrDefault("LEDGR00", 0L), 8))).append('\n');
        sb.append(detailLine("RECON00  records merged:", formatUnsignedLong(stageCounts.getOrDefault("RECON00", 0L), 8))).append('\n');
        sb.append(detailLine("REGRPT00 records merged:", formatUnsignedLong(stageCounts.getOrDefault("REGRPT00", 0L), 8))).append('\n');
        sb.append(dash).append('\n');
        sb.append(detailLine("Total records in master trail:", formatUnsignedLong(totalMerged, 8))).append('\n');
        sb.append('\n');

        sb.append("     SECTION 2: HASH CHAIN VERIFICATION").append('\n');
        sb.append(dash).append('\n');
        sb.append("     File                  Records   Breaks  Status").append('\n');
        sb.append(dash).append('\n');
        String verifyLine = "     "
                + padRight("master-audit-trail", 20) + "  "
                + formatPicZInt(verifyCount, 8) + "  "
                + formatPicZInt(verifyBreaks, 5) + "  "
                + (verifyBreaks == 0 ? "INTACT" : "BROKEN");
        sb.append(stripTrailingSpaces(verifyLine)).append('\n');
        sb.append('\n');

        sb.append("     SECTION 3: AUDIT SUMMARY").append('\n');
        sb.append(dash).append('\n');
        sb.append(detailLine("Total audit records consolidated:", formatUnsignedLong(totalMerged, 8))).append('\n');
        sb.append(detailLine("Hash chains verified:", formatUnsignedLong(chainsVerified, 3))).append('\n');
        sb.append(detailLine("Hash chains broken:", formatUnsignedLong(chainsBroken, 3))).append('\n');
        sb.append(detailLine("Total chain breaks:", formatUnsignedLong(verifyBreaks, 5))).append('\n');
        sb.append(dash).append('\n');
        if (verifyBreaks == 0) {
            sb.append(detailLine("OVERALL INTEGRITY: VERIFIED", "")).append('\n');
        } else {
            sb.append(detailLine("*** INTEGRITY COMPROMISED ***", "")).append('\n');
        }
        sb.append(sep).append('\n');
        sb.append("     *** END OF REPORT ***").append('\n');
        return sb.toString();
    }

    private String detailLine(String label, String value) {
        return stripTrailingSpaces("     " + padRight(label, 40) + value);
    }
}
