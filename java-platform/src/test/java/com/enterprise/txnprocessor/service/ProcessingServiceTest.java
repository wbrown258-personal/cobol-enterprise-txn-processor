package com.enterprise.txnprocessor.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.domain.TransactionRecord;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.ErrorEntity;
import com.enterprise.txnprocessor.entity.JournalEntryEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.ErrorRepository;
import com.enterprise.txnprocessor.repository.JournalEntryRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ProcessingServiceTest {

    @Autowired private ProcessingService processingService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private JournalEntryRepository journalEntryRepository;
    @Autowired private ErrorRepository errorRepository;

    @Test
    void feeScheduleByTierWithTruncation() {
        // S=0.0015: 25.00 * 0.0015 = 0.0375 -> truncated to 0.03
        assertThat(processingService.calculateFee(new BigDecimal("25.00"), "S"))
                .isEqualByComparingTo("0.03");
        // P=0.0008: 100.00 * 0.0008 = 0.08
        assertThat(processingService.calculateFee(new BigDecimal("100.00"), "P"))
                .isEqualByComparingTo("0.08");
        // I=0.0003: 100.00 * 0.0003 = 0.03
        assertThat(processingService.calculateFee(new BigDecimal("100.00"), "I"))
                .isEqualByComparingTo("0.03");
        // Unknown tier defaults to Standard
        assertThat(processingService.calculateFee(new BigDecimal("25.00"), "X"))
                .isEqualByComparingTo("0.03");
    }

    @Test
    void interestBandsFlatDailyRateTruncated() {
        assertThat(processingService.calculateDailyInterest(new BigDecimal("-100.00")))
                .isEqualByComparingTo("0.00");
        assertThat(processingService.calculateDailyInterest(BigDecimal.ZERO))
                .isEqualByComparingTo("0.00");
        // Band 1: <= 10000 -> 0.0150/365 = 0.00004109 * 8500 = 0.349265 -> 0.34
        assertThat(processingService.calculateDailyInterest(new BigDecimal("8500.00")))
                .isEqualByComparingTo("0.34");
        // Band 2: <= 100000 -> 0.0225/365 = 0.00006164 * 48500 = 2.98954 -> 2.98
        assertThat(processingService.calculateDailyInterest(new BigDecimal("48500.00")))
                .isEqualByComparingTo("2.98");
        // Band 3: > 100000 -> 0.0310/365 = 0.00008493 * 124200 = 10.548306 -> 10.54
        assertThat(processingService.calculateDailyInterest(new BigDecimal("124200.00")))
                .isEqualByComparingTo("10.54");
    }

    @Test
    void withdrawalOverdraftAndTransferLimitEnforcement() {
        String runId = UUID.randomUUID().toString();
        seedAccount(runId, 1, "ACCT00000001", "S", "1000.00", "500.00", "200.00");
        seedAccount(runId, 2, "ACCT00000002", "P", "500.00", "0.00", "0.00"); // XFR limit=0 (skipped)

        // Deposit 100 -> bal=1100
        seedValidTxn(runId, 1, 1, "DEP", "ACCT00000001", "", "100.00", "");
        // Withdrawal 1250 (within bal 1100 + overdraft 200 = 1300) -> bal=-150
        seedValidTxn(runId, 2, 2, "WDR", "ACCT00000001", "", "1250.00", "");
        // Withdrawal 100 (exceeds -150 + 200 = 50) -> E02 fail
        seedValidTxn(runId, 3, 3, "WDR", "ACCT00000001", "", "100.00", "");
        // Transfer 600 from ACCT1 (exceeds daily XFR limit 500) -> E04 fail
        seedValidTxn(runId, 4, 4, "XFR", "ACCT00000001", "ACCT00000002", "600.00", "");
        // Transfer 300 from ACCT2 (limit=0 skipped, within bal 500) -> succeeds
        seedValidTxn(runId, 5, 5, "XFR", "ACCT00000002", "ACCT00000001", "300.00", "");
        // Fee on ACCT1 (orig 25.00 -> computed 0.03)
        seedValidTxn(runId, 6, 6, "FEE", "ACCT00000001", "", "25.00", "");

        StepResult res = processingService.execute(runId, "20260331", "120000");

        assertThat(res.returnCode()).isEqualTo(4);
        assertThat(res.metrics().get("transactionsProcessed")).isEqualTo(4L);
        assertThat(res.metrics().get("transactionsFailed")).isEqualTo(2L);

        List<ErrorEntity> errors = errorRepository.findByBatchRunIdOrderByIdAsc(runId);
        assertThat(errors).extracting(ErrorEntity::getCode).containsExactly("E02", "E04");

        AccountEntity acct1 = accountRepository.findByBatchRunIdAndAccountNum(runId, "ACCT00000001").orElseThrow();
        // 1000 + 100 - 1250 + 300 - 0.03 = 149.97
        assertThat(acct1.getCurrentBalance()).isEqualByComparingTo("149.97");

        TransactionEntity feeTxn = transactionRepository.findByBatchRunIdOrderByLineOrderAsc(runId).get(5);
        assertThat(feeTxn.getOriginalAmount()).isEqualByComparingTo("25.00");
        assertThat(feeTxn.getAmount()).isEqualByComparingTo("0.03");

        List<JournalEntryEntity> journals = journalEntryRepository.findByBatchRunIdOrderByEntryNumAsc(runId);
        assertThat(journals).hasSize(4);
        assertThat(journals.get(0).getDebitAccount()).isEqualTo("SUSPENSE0001");
        assertThat(journals.get(0).getCreditAccount()).isEqualTo("ACCT00000001");
        assertThat(journals.get(3).getCreditAccount()).isEqualTo("FEREVENUE001");
    }

    private void seedAccount(String runId, int order, String num, String tier,
                             String bal, String xfrLimit, String overdraft) {
        accountRepository.save(AccountEntity.fromRecord(runId, order, new AccountRecord(
                num, "TEST ACCOUNT                  ", "CHK", tier, "A", "USD",
                new BigDecimal(bal), new BigDecimal(bal),
                BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO,
                new BigDecimal(xfrLimit), new BigDecimal(overdraft),
                BigDecimal.ONE, "FINA", "20200101", "20260330", "BR001 "
        )));
    }

    private void seedValidTxn(String runId, int order, long seq, String type, String src, String tgt,
                              String amt, String reason) {
        transactionRepository.save(TransactionEntity.fromRecord(runId, order, new TransactionRecord(
                seq, "20260331", "120000", type, src, tgt,
                new BigDecimal(amt), "USD", "TEST", "OP0001  ", "BR001 ",
                reason, "V", "   ", 1, "                "
        )));
    }
}
