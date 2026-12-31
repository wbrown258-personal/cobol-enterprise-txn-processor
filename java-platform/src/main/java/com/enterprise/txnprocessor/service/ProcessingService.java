package com.enterprise.txnprocessor.service;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.entity.ErrorEntity;
import com.enterprise.txnprocessor.entity.JournalEntryEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.repository.ErrorRepository;
import com.enterprise.txnprocessor.repository.JournalEntryRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 2: Transaction Processing Engine (replaces TXNPRC00.cbl).
 *
 * Uses BigDecimal with RoundingMode.DOWN (truncation) throughout to replicate
 * COBOL COMPUTE without ROUNDED.
 */
@Service
public class ProcessingService {

    private static final Logger log = LoggerFactory.getLogger(ProcessingService.class);
    public static final String PROGRAM_ID = "TXNPRC00";

    public static final String SUSPENSE_ACCOUNT = "SUSPENSE0001";
    public static final String FEE_REVENUE_ACCOUNT = "FEREVENUE001";
    public static final String INT_EXPENSE_ACCOUNT = "INTEXPENS001";

    private static final BigDecimal FEE_STANDARD = new BigDecimal("0.0015");
    private static final BigDecimal FEE_PREMIUM = new BigDecimal("0.0008");
    private static final BigDecimal FEE_INSTITUTIONAL = new BigDecimal("0.0003");

    private static final BigDecimal INT_BAND1_LIMIT = new BigDecimal("10000.00");
    private static final BigDecimal INT_BAND1_RATE = new BigDecimal("0.0150");
    private static final BigDecimal INT_BAND2_LIMIT = new BigDecimal("100000.00");
    private static final BigDecimal INT_BAND2_RATE = new BigDecimal("0.0225");
    private static final BigDecimal INT_BAND3_RATE = new BigDecimal("0.0310");
    private static final BigDecimal DAYS_IN_YEAR = new BigDecimal("365");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final ErrorRepository errorRepository;
    private final AuditRepository auditRepository;
    private final AuditHashService auditHashService;
    private final PipelineProperties properties;

    public ProcessingService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            JournalEntryRepository journalEntryRepository,
            ErrorRepository errorRepository,
            AuditRepository auditRepository,
            AuditHashService auditHashService,
            PipelineProperties properties
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.errorRepository = errorRepository;
        this.auditRepository = auditRepository;
        this.auditHashService = auditHashService;
        this.properties = properties;
    }

    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime) {
        List<TransactionEntity> validTxns = transactionRepository
                .findByBatchRunIdAndStatusOrderByLineOrderAsc(batchRunId, "V");

        long txnRead = 0;
        long txnProcessed = 0;
        long txnFailed = 0;
        long journalSeq = 0;
        long auditSeq = 0;
        long errorSeq = 0;
        String prevHash = AuditHashService.GENESIS_HASH;
        String prevHmac = "";

        for (TransactionEntity txn : validTxns) {
            txnRead++;
            AccountEntity src = accountRepository
                    .findByBatchRunIdAndAccountNum(batchRunId, padRight(txn.getSourceAccount(), 12))
                    .orElseThrow(() -> new IllegalStateException("Validated source account missing: " + txn.getSourceAccount()));

            boolean success = true;
            BigDecimal beforeBal = src.getCurrentBalance();
            BigDecimal afterBal = beforeBal;
            JournalEntryEntity jrn = null;
            boolean skipJournalAndAudit = false;

            switch (txn.getType()) {
                case "DEP" -> {
                    src.setCurrentBalance(truncate(src.getCurrentBalance().add(txn.getAmount()), 2));
                    afterBal = src.getCurrentBalance();
                    src.setDailyCreditTotal(truncate(src.getDailyCreditTotal().add(txn.getAmount()), 2));
                    src.setDailyTxnCount(src.getDailyTxnCount() + 1);
                    src.setLastTxnDate(runDate);
                    accountRepository.save(src);

                    journalSeq++;
                    jrn = buildJournal(batchRunId, journalSeq, txn.getSequenceNum(), runDate, runTime,
                            SUSPENSE_ACCOUNT, src.getAccountNum(), txn.getAmount(), "PRI",
                            "Deposit to customer account");
                }
                case "WDR" -> {
                    BigDecimal effectiveBal = src.getCurrentBalance().add(src.getOverdraftLimit());
                    if (txn.getAmount().compareTo(effectiveBal) > 0) {
                        success = false;
                        errorSeq++;
                        saveError(batchRunId, errorSeq, txn, runDate, runTime, "E02",
                                "Insufficient funds for transaction");
                    } else {
                        src.setCurrentBalance(truncate(src.getCurrentBalance().subtract(txn.getAmount()), 2));
                        afterBal = src.getCurrentBalance();
                        src.setDailyDebitTotal(truncate(src.getDailyDebitTotal().add(txn.getAmount()), 2));
                        src.setDailyTxnCount(src.getDailyTxnCount() + 1);
                        src.setLastTxnDate(runDate);
                        accountRepository.save(src);

                        journalSeq++;
                        jrn = buildJournal(batchRunId, journalSeq, txn.getSequenceNum(), runDate, runTime,
                                src.getAccountNum(), SUSPENSE_ACCOUNT, txn.getAmount(), "PRI",
                                "Withdrawal from customer account");
                    }
                }
                case "XFR" -> {
                    AccountEntity tgt = accountRepository
                            .findByBatchRunIdAndAccountNum(batchRunId, padRight(txn.getTargetAccount(), 12))
                            .orElseThrow(() -> new IllegalStateException("Validated target account missing: " + txn.getTargetAccount()));

                    BigDecimal projectedXfr = src.getDailyXfrTotal().add(txn.getAmount());
                    if (src.getDailyXfrLimit().compareTo(BigDecimal.ZERO) > 0
                            && projectedXfr.compareTo(src.getDailyXfrLimit()) > 0) {
                        success = false;
                        errorSeq++;
                        saveError(batchRunId, errorSeq, txn, runDate, runTime, "E04",
                                "Daily transfer limit exceeded");
                    } else {
                        BigDecimal effectiveBal = src.getCurrentBalance().add(src.getOverdraftLimit());
                        if (txn.getAmount().compareTo(effectiveBal) > 0) {
                            success = false;
                            errorSeq++;
                            saveError(batchRunId, errorSeq, txn, runDate, runTime, "E02",
                                    "Insufficient funds for transaction");
                        } else {
                            src.setCurrentBalance(truncate(src.getCurrentBalance().subtract(txn.getAmount()), 2));
                            src.setDailyDebitTotal(truncate(src.getDailyDebitTotal().add(txn.getAmount()), 2));
                            src.setDailyXfrTotal(truncate(src.getDailyXfrTotal().add(txn.getAmount()), 2));
                            src.setDailyTxnCount(src.getDailyTxnCount() + 1);
                            src.setLastTxnDate(runDate);

                            tgt.setCurrentBalance(truncate(tgt.getCurrentBalance().add(txn.getAmount()), 2));
                            tgt.setDailyCreditTotal(truncate(tgt.getDailyCreditTotal().add(txn.getAmount()), 2));
                            tgt.setDailyTxnCount(tgt.getDailyTxnCount() + 1);
                            tgt.setLastTxnDate(runDate);

                            afterBal = src.getCurrentBalance();
                            accountRepository.save(src);
                            accountRepository.save(tgt);

                            journalSeq++;
                            jrn = buildJournal(batchRunId, journalSeq, txn.getSequenceNum(), runDate, runTime,
                                    src.getAccountNum(), tgt.getAccountNum(), txn.getAmount(), "PRI",
                                    "Inter-account transfer");
                        }
                    }
                }
                case "FEE" -> {
                    BigDecimal feeAmount = calculateFee(txn.getAmount(), src.getTier());
                    src.setCurrentBalance(truncate(src.getCurrentBalance().subtract(feeAmount), 2));
                    afterBal = src.getCurrentBalance();
                    src.setDailyDebitTotal(truncate(src.getDailyDebitTotal().add(feeAmount), 2));
                    src.setDailyTxnCount(src.getDailyTxnCount() + 1);
                    accountRepository.save(src);

                    // Overwrite active TXN-AMOUNT for COBOL parity while keeping originalAmount intact
                    txn.setAmount(feeAmount);
                    journalSeq++;
                    jrn = buildJournal(batchRunId, journalSeq, txn.getSequenceNum(), runDate, runTime,
                            src.getAccountNum(), FEE_REVENUE_ACCOUNT, feeAmount, "FEE",
                            "Transaction fee assessment");
                }
                case "INT" -> {
                    BigDecimal effectiveBal = src.getCurrentBalance();
                    BigDecimal intAmount = calculateDailyInterest(effectiveBal);

                    if (properties.isCobolBand1InterestQuirk()
                            && effectiveBal.compareTo(INT_BAND1_LIMIT) <= 0) {
                        // Replicates missing END-IFs in TXNPRC00.cbl lines 488-505 when parity quirk is enabled
                        skipJournalAndAudit = true;
                    } else {
                        src.setCurrentBalance(truncate(src.getCurrentBalance().add(intAmount), 2));
                        afterBal = src.getCurrentBalance();
                        src.setDailyCreditTotal(truncate(src.getDailyCreditTotal().add(intAmount), 2));
                        src.setDailyTxnCount(src.getDailyTxnCount() + 1);
                        accountRepository.save(src);

                        txn.setAmount(intAmount);
                        journalSeq++;
                        jrn = buildJournal(batchRunId, journalSeq, txn.getSequenceNum(), runDate, runTime,
                                INT_EXPENSE_ACCOUNT, src.getAccountNum(), intAmount, "INT",
                                "Daily interest accrual");
                    }
                }
                case "ADJ" -> {
                    // Exact COBOL parity: updates current balance & txn count, NOT dailyCreditTotal
                    src.setCurrentBalance(truncate(src.getCurrentBalance().add(txn.getAmount()), 2));
                    afterBal = src.getCurrentBalance();
                    src.setDailyTxnCount(src.getDailyTxnCount() + 1);
                    src.setLastTxnDate(runDate);
                    accountRepository.save(src);

                    journalSeq++;
                    jrn = buildJournal(batchRunId, journalSeq, txn.getSequenceNum(), runDate, runTime,
                            SUSPENSE_ACCOUNT, src.getAccountNum(), txn.getAmount(), "ADJ",
                            "Adjustment: " + padRight(txn.getReasonCode(), 4));
                }
                default -> throw new IllegalStateException("Unexpected validated transaction type: " + txn.getType());
            }

            if (success) {
                if (jrn != null) {
                    journalEntryRepository.save(jrn);
                }
                if (!skipJournalAndAudit) {
                    auditSeq++;
                    AuditEntity aud = buildProcessAudit(batchRunId, auditSeq, runDate, runTime, txn,
                            beforeBal, afterBal, prevHash, prevHmac);
                    prevHash = aud.getCurrHash();
                    prevHmac = aud.getHmacHash() != null ? aud.getHmacHash() : "";
                    auditRepository.save(aud);
                }
                txn.setStatus("C");
                transactionRepository.save(txn);
                txnProcessed++;
            } else {
                txn.setStatus("R");
                transactionRepository.save(txn);
                txnFailed++;
            }
        }

        int rc = txnFailed > 0 ? 4 : 0;
        log.info("TXNPRC00 complete: read={}, processed={}, failed={}, journals={}, rc={}",
                txnRead, txnProcessed, txnFailed, journalSeq, rc);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("transactionsRead", txnRead);
        metrics.put("transactionsProcessed", txnProcessed);
        metrics.put("transactionsFailed", txnFailed);
        metrics.put("journalEntries", journalSeq);
        return new StepResult(PROGRAM_ID, "Transaction Processing", rc, metrics);
    }

    /**
     * Fee schedule by tier: S=0.0015, P=0.0008, I=0.0003, unknown defaults to S.
     * Truncated to 2 decimal places (RoundingMode.DOWN).
     */
    public BigDecimal calculateFee(BigDecimal amount, String tier) {
        BigDecimal rate = switch (tier == null ? "" : tier) {
            case "S" -> FEE_STANDARD;
            case "P" -> FEE_PREMIUM;
            case "I" -> FEE_INSTITUTIONAL;
            default -> FEE_STANDARD;
        };
        return amount.multiply(rate).setScale(2, RoundingMode.DOWN);
    }

    /**
     * Interest bands: <=0 -> 0; <=10,000 -> 1.50%; <=100,000 -> 2.25%; >100,000 -> 3.10%.
     * Matches COBOL PIC 9V9(08) dailyRate = rate / 365 (truncated to 8 decimals),
     * then balance * dailyRate truncated to 2 decimals.
     */
    public BigDecimal calculateDailyInterest(BigDecimal balance) {
        if (balance.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
        }
        BigDecimal annualRate;
        if (balance.compareTo(INT_BAND1_LIMIT) <= 0) {
            annualRate = INT_BAND1_RATE;
        } else if (balance.compareTo(INT_BAND2_LIMIT) <= 0) {
            annualRate = INT_BAND2_RATE;
        } else {
            annualRate = INT_BAND3_RATE;
        }
        BigDecimal dailyRate = annualRate.divide(DAYS_IN_YEAR, 8, RoundingMode.DOWN);
        return balance.multiply(dailyRate).setScale(2, RoundingMode.DOWN);
    }

    private JournalEntryEntity buildJournal(
            String batchRunId, long entryNum, long txnSeq, String runDate, String runTime,
            String debitAcct, String creditAcct, BigDecimal amount, String entryType, String desc
    ) {
        JournalEntryEntity jrn = new JournalEntryEntity();
        jrn.setBatchRunId(batchRunId);
        jrn.setEntryNum(entryNum);
        jrn.setTxnSequence(txnSeq);
        jrn.setDate(runDate);
        jrn.setTime(runTime);
        jrn.setDebitAccount(padRight(debitAcct, 12));
        jrn.setCreditAccount(padRight(creditAcct, 12));
        jrn.setAmount(truncate(amount, 2));
        jrn.setEntryType(entryType);
        jrn.setDescription(padRight(desc, 40));
        jrn.setProgramId(PROGRAM_ID);
        jrn.setStatus("P");
        return jrn;
    }

    private void saveError(
            String batchRunId, long errorSeq, TransactionEntity txn,
            String runDate, String runTime, String code, String description
    ) {
        ErrorEntity err = new ErrorEntity();
        err.setBatchRunId(batchRunId);
        err.setSequenceNum(errorSeq);
        err.setTxnSequence(txn.getSequenceNum());
        err.setDate(runDate);
        err.setTime(runTime);
        err.setCode(code);
        err.setSeverity("E");
        err.setProgramId(PROGRAM_ID);
        err.setDescription(padRight(description, 50));
        err.setSourceAccount(padRight(txn.getSourceAccount(), 12));
        err.setTargetAccount(padRight(txn.getTargetAccount(), 12));
        err.setAmount(txn.getAmount());
        err.setOriginalType(padRight(txn.getType(), 3));
        err.setReprocessFlag("Y");
        errorRepository.save(err);
    }

    private AuditEntity buildProcessAudit(
            String batchRunId, long seq, String runDate, String runTime,
            TransactionEntity txn, BigDecimal beforeBal, BigDecimal afterBal,
            String prevHash, String prevHmac
    ) {
        AuditEntity aud = new AuditEntity();
        aud.setBatchRunId(batchRunId);
        aud.setStage(PROGRAM_ID);
        aud.setSequenceNum(seq);
        aud.setDate(runDate);
        aud.setTime(runTime);
        aud.setProgramId(PROGRAM_ID);
        aud.setActionCode("PRC");
        aud.setTxnSequence(txn.getSequenceNum());
        aud.setAccountNum(padRight(txn.getSourceAccount(), 12));
        aud.setAmount(txn.getAmount());
        aud.setBeforeBalance(truncate(beforeBal, 2));
        aud.setAfterBalance(truncate(afterBal, 2));
        aud.setOperatorId(padRight(txn.getOperatorId(), 8));
        aud.setDescription(padRight("Processed " + txn.getType() + " transaction", 50));
        aud.setPrevHash(prevHash);
        aud.setCurrHash(auditHashService.computeLegacyHash(seq, txn.getSequenceNum(), prevHash));
        aud.setChainStatus(seq == 1 ? "F" : "V");
        if (auditHashService.isHmacEnabled()) {
            aud.setHmacHash(auditHashService.computeHmacChain(
                    seq, PROGRAM_ID, "PRC", txn.getSequenceNum(),
                    aud.getAccountNum(), txn.getAmount().toPlainString(), prevHmac));
        }
        return aud;
    }
}
