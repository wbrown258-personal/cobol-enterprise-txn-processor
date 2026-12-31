package com.enterprise.txnprocessor.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.domain.TransactionRecord;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.ErrorEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.ErrorRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ValidationServiceTest {

    @Autowired private ValidationService validationService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private ErrorRepository errorRepository;

    @Test
    void enforcesAllValidationRulesAndReturnsRc4OnRejects() {
        String runId = UUID.randomUUID().toString();
        seedAccount(runId, 1, "ACCT00000001", "A", "USD");
        seedAccount(runId, 2, "ACCT00000002", "F", "USD");
        seedAccount(runId, 3, "ACCT00000003", "D", "EUR"); // Dormant + EUR

        int order = 0;
        // Valid deposit
        seedTxn(runId, ++order, 1, "DEP", "ACCT00000001", "", "100.00", "USD", "");
        // Duplicate sequence -> E06
        seedTxn(runId, ++order, 1, "DEP", "ACCT00000001", "", "100.00", "USD", "");
        // Zero amount -> E08
        seedTxn(runId, ++order, 2, "DEP", "ACCT00000001", "", "0.00", "USD", "");
        // Exceeds max amount -> E08
        seedTxn(runId, ++order, 3, "DEP", "ACCT00000001", "", "100000000000.00", "USD", "");
        // Frozen account -> E03
        seedTxn(runId, ++order, 4, "DEP", "ACCT00000002", "", "50.00", "USD", "");
        // Unknown account -> E01
        seedTxn(runId, ++order, 5, "DEP", "UNKNOWN00001", "", "50.00", "USD", "");
        // Invalid currency -> E05
        seedTxn(runId, ++order, 6, "DEP", "ACCT00000001", "", "50.00", "XYZ", "");
        // Invalid type -> E07
        seedTxn(runId, ++order, 7, "ZZZ", "ACCT00000001", "", "50.00", "USD", "");
        // ADJ missing reason -> E08
        seedTxn(runId, ++order, 8, "ADJ", "ACCT00000001", "", "50.00", "USD", "");
        // Known gap parity: Dormant ('D') account + USD currency on EUR account -> accepted
        seedTxn(runId, ++order, 9, "DEP", "ACCT00000003", "", "25.00", "USD", "");

        StepResult res = validationService.execute(runId, "20260331", "120000");

        assertThat(res.returnCode()).isEqualTo(4);
        assertThat(res.metrics().get("recordsRead")).isEqualTo(10L);
        assertThat(res.metrics().get("recordsValid")).isEqualTo(2L);
        assertThat(res.metrics().get("recordsRejected")).isEqualTo(8L);

        List<ErrorEntity> errors = errorRepository.findByBatchRunIdOrderByIdAsc(runId);
        assertThat(errors).extracting(ErrorEntity::getCode)
                .containsExactly("E06", "E08", "E08", "E03", "E01", "E05", "E07", "E08");

        List<TransactionEntity> valid = transactionRepository.findByBatchRunIdAndStatusOrderByLineOrderAsc(runId, "V");
        assertThat(valid).extracting(TransactionEntity::getSequenceNum).containsExactly(1L, 9L);
    }

    @Test
    void rejectsNegativeAmountsAndDuplicateAfterRejectedAdjustment() {
        String runId = UUID.randomUUID().toString();
        seedAccount(runId, 1, "ACCT00000001", "A", "USD");
        // Negative amount -> E08
        seedTxn(runId, 1, 200, "WDR", "ACCT00000001", "", "-50.00", "USD", "");
        // ADJ missing reason -> E08, but sequence 201 recorded as seen
        seedTxn(runId, 2, 201, "ADJ", "ACCT00000001", "", "25.00", "USD", "");
        // Later DEP reusing sequence 201 -> E06 duplicate (matching COBOL)
        seedTxn(runId, 3, 201, "DEP", "ACCT00000001", "", "25.00", "USD", "");

        StepResult res = validationService.execute(runId, "20260331", "120000");
        assertThat(res.returnCode()).isEqualTo(4);
        assertThat(res.metrics().get("recordsValid")).isEqualTo(0L);
        assertThat(errorRepository.findByBatchRunIdOrderByIdAsc(runId))
                .extracting(ErrorEntity::getCode)
                .containsExactly("E08", "E08", "E06");
    }

    @Test
    void returnsRc0WhenAllValid() {
        String runId = UUID.randomUUID().toString();
        seedAccount(runId, 1, "ACCT00000001", "A", "USD");
        seedTxn(runId, 1, 100, "DEP", "ACCT00000001", "", "250.00", "USD", "");

        StepResult res = validationService.execute(runId, "20260331", "120000");
        assertThat(res.returnCode()).isEqualTo(0);
    }

    private void seedAccount(String runId, int order, String num, String status, String curr) {
        accountRepository.save(AccountEntity.fromRecord(runId, order, new AccountRecord(
                num, "TEST ACCOUNT                  ", "CHK", "S", status, curr,
                new BigDecimal("1000.00"), new BigDecimal("1000.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO,
                new BigDecimal("10000.00"), new BigDecimal("500.00"),
                BigDecimal.ONE, "FINA", "20200101", "20260330", "BR001 "
        )));
    }

    private void seedTxn(String runId, int order, long seq, String type, String src, String tgt,
                         String amt, String curr, String reason) {
        transactionRepository.save(TransactionEntity.fromRecord(runId, order, new TransactionRecord(
                seq, "20260331", "120000", type, src, tgt,
                new BigDecimal(amt), curr, "TEST", "OP0001  ", "BR001 ",
                reason, "P", "   ", 1, "                "
        )));
    }
}
