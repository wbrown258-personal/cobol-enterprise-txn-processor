package com.enterprise.txnprocessor.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.domain.TransactionRecord;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class RegulatoryAndAuditServiceTest {

    @Autowired private RegulatoryReportService regulatoryReportService;
    @Autowired private AuditService auditService;
    @Autowired private AuditHashService auditHashService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private AuditRepository auditRepository;
    @Autowired private PipelineProperties properties;

    @Test
    void regulatoryReportChecksCarThresholdAndLargeTransactions() {
        String runId = UUID.randomUUID().toString();
        // High risk weight (2.00) -> Tier1 = 10% of 100k = 10k; RWA = 200k; CAR = 0.05 < 0.08 -> NON-COMPLIANT
        accountRepository.save(AccountEntity.fromRecord(runId, 1, new AccountRecord(
                "ACCT00000001", "HIGH RISK                     ", "LON", "I", "A", "USD",
                new BigDecimal("100000.00"), new BigDecimal("100000.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("2.00"),
                "FINA", "20200101", "20260331", "BR001 "
        )));
        transactionRepository.save(TransactionEntity.fromRecord(runId, 1, new TransactionRecord(
                1, "20260331", "120000", "DEP", "ACCT00000001", "",
                new BigDecimal("10000.00"), "USD", "EXACT THRESHOLD", "OP0001  ",
                "BR001 ", "", "C", "   ", 1, "                "
        )));
        transactionRepository.save(TransactionEntity.fromRecord(runId, 2, new TransactionRecord(
                2, "20260331", "120000", "DEP", "ACCT00000001", "",
                new BigDecimal("9999.99"), "USD", "BELOW THRESHOLD", "OP0001  ",
                "BR001 ", "", "C", "   ", 1, "                "
        )));

        StepResult res = regulatoryReportService.execute(runId, "20260331", "120000");

        assertThat(res.returnCode()).isEqualTo(0);
        assertThat(res.metrics().get("largeTransactions")).isEqualTo(1);
        assertThat((BigDecimal) res.metrics().get("carRatio")).isEqualByComparingTo("0.0500");
        assertThat(res.metrics().get("carCompliant")).isEqualTo(false);
        assertThat(res.reportContent()).contains("NON-COMPLIANT");
    }

    @Test
    void auditServiceConsolidatesAndDetectsTamperingWithRc12() {
        String runId = UUID.randomUUID().toString();
        AuditEntity src = new AuditEntity();
        src.setBatchRunId(runId);
        src.setStage("TXNVAL00");
        src.setSequenceNum(1);
        src.setDate("20260331");
        src.setTime("120000");
        src.setProgramId("TXNVAL00");
        src.setActionCode("VAL");
        src.setTxnSequence(42);
        src.setAccountNum("ACCT00000001");
        src.setAmount(new BigDecimal("100.00"));
        src.setBeforeBalance(BigDecimal.ZERO);
        src.setAfterBalance(BigDecimal.ZERO);
        src.setOperatorId("OP0001  ");
        src.setDescription("Validated");
        src.setPrevHash(AuditHashService.GENESIS_HASH);
        src.setCurrHash(auditHashService.computeLegacyHash(1, 42, AuditHashService.GENESIS_HASH));
        src.setChainStatus("F");
        auditRepository.save(src);

        // Missing other 4 stages -> warning, continues, RC=0
        StepResult intact = auditService.execute(runId, "20260331", "120000");
        assertThat(intact.returnCode()).isEqualTo(0);
        assertThat(intact.metrics().get("chainBreaks")).isEqualTo(0L);

        // Tamper with stored master hash -> RC=12
        List<AuditEntity> master = auditRepository.findByBatchRunIdAndStageOrderBySequenceNumAsc(runId, "MASTER");
        master.get(0).setCurrHash("9999999999999999");
        auditRepository.saveAndFlush(master.get(0));

        StepResult tampered = auditService.verifyMasterChain(runId, "20260331", "120000");
        assertThat(tampered.returnCode()).isEqualTo(12);
        assertThat(tampered.metrics().get("chainBreaks")).isEqualTo(1L);
    }

    @Test
    void hmacFeatureFlagDetectsAmountTampering() {
        boolean prev = properties.getAudit().isHmacEnabled();
        String prevSecret = properties.getAudit().getHmacSecret();
        try {
            properties.getAudit().setHmacEnabled(true);
            properties.getAudit().setHmacSecret("test-hmac-secret-key-for-unit-test");
            String runId = UUID.randomUUID().toString();
            AuditEntity src = new AuditEntity();
            src.setBatchRunId(runId);
            src.setStage("TXNVAL00");
            src.setSequenceNum(1);
            src.setDate("20260331");
            src.setTime("120000");
            src.setProgramId("TXNVAL00");
            src.setActionCode("VAL");
            src.setTxnSequence(7);
            src.setAccountNum("ACCT00000001");
            src.setAmount(new BigDecimal("500.00"));
            src.setBeforeBalance(BigDecimal.ZERO);
            src.setAfterBalance(BigDecimal.ZERO);
            src.setOperatorId("OP0001  ");
            src.setDescription("Validated");
            src.setPrevHash(AuditHashService.GENESIS_HASH);
            src.setCurrHash(auditHashService.computeLegacyHash(1, 7, AuditHashService.GENESIS_HASH));
            src.setChainStatus("F");
            auditRepository.save(src);

            StepResult intact = auditService.execute(runId, "20260331", "120000");
            assertThat(intact.returnCode()).isEqualTo(0);

            // Tamper with amount only (legacy hash ignores amount, HMAC catches it!)
            AuditEntity m = auditRepository.findByBatchRunIdAndStageOrderBySequenceNumAsc(runId, "MASTER").get(0);
            m.setAmount(new BigDecimal("999999.00"));
            auditRepository.saveAndFlush(m);

            StepResult tampered = auditService.verifyMasterChain(runId, "20260331", "120000");
            assertThat(tampered.returnCode()).isEqualTo(12);

            // Blank HMAC secret fails fast when HMAC signing is enabled
            properties.getAudit().setHmacSecret("");
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    auditHashService.computeHmacChain(1, "TXNVAL00", "VAL", 7, "ACCT00000001", "500.00", ""))
                    .isInstanceOf(IllegalStateException.class);
        } finally {
            properties.getAudit().setHmacEnabled(prev);
            properties.getAudit().setHmacSecret(prevSecret);
        }
    }
}
