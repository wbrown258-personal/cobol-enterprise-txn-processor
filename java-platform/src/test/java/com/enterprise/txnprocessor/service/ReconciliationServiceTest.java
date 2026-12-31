package com.enterprise.txnprocessor.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.ExceptionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.ExceptionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ReconciliationServiceTest {

    @Autowired private ReconciliationService reconciliationService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private ExceptionRepository exceptionRepository;

    @Test
    void detectsToleranceDiscrepancyAndAllThreeAnomalyTypes() {
        String runId = UUID.randomUUID().toString();

        // Account 1: within $1.00 tolerance -> balanced; >50 txns -> VOL WARN; >200% swing -> SWG CRIT
        accountRepository.save(AccountEntity.fromRecord(runId, 1, new AccountRecord(
                "ACCT00000001", "HIGH ACTIVITY                 ", "CHK", "S", "A", "USD",
                new BigDecimal("100.00"), new BigDecimal("400.50"),
                BigDecimal.ZERO, new BigDecimal("300.00"), 51, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE, "FINA", "20200101", "20260331", "BR001 "
        )));
        // Account 2: >$1.00 discrepancy -> WARN
        accountRepository.save(AccountEntity.fromRecord(runId, 2, new AccountRecord(
                "ACCT00000002", "IMBALANCED ACCT               ", "CHK", "S", "A", "USD",
                new BigDecimal("1000.00"), new BigDecimal("1005.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, 1, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE, "FINA", "20200101", "20260331", "BR001 "
        )));
        // Account 3: Suspense non-zero -> SUS WARN
        accountRepository.save(AccountEntity.fromRecord(runId, 3, new AccountRecord(
                "SUSPENSE0001", "SUSPENSE                      ", "SUS", "I", "A", "USD",
                BigDecimal.ZERO, new BigDecimal("50.00"),
                BigDecimal.ZERO, new BigDecimal("50.00"), 1, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE, "FINA", "20200101", "20260331", "BR001 "
        )));

        StepResult res = reconciliationService.execute(runId, "20260331", "120000");

        assertThat(res.returnCode()).isEqualTo(0);
        assertThat(res.metrics().get("accountsBalanced")).isEqualTo(2);
        assertThat(res.metrics().get("accountsImbalanced")).isEqualTo(1);
        assertThat(res.metrics().get("exceptionsFound")).isEqualTo(3);

        List<ExceptionEntity> exceptions = exceptionRepository.findByBatchRunIdOrderByIdAsc(runId);
        assertThat(exceptions).extracting(ExceptionEntity::getExceptionType)
                .containsExactly("VOL", "SWG", "SUS");
    }

    @Test
    void returnsRc8OnDoubleEntryImbalance() {
        String runId = UUID.randomUUID().toString();
        StepResult res = reconciliationService.execute(runId, "20260331", "120000", new BigDecimal("10.00"));
        assertThat(res.returnCode()).isEqualTo(8);
        assertThat(res.metrics().get("status")).isEqualTo("FAIL");
    }
}
