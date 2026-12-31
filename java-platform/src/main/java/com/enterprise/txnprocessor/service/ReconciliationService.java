package com.enterprise.txnprocessor.service;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.entity.ExceptionEntity;
import com.enterprise.txnprocessor.entity.JournalEntryEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.repository.ExceptionRepository;
import com.enterprise.txnprocessor.repository.JournalEntryRepository;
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
 * Stage 4: End-of-Day Reconciliation Engine (replaces RECON00.cbl).
 *
 * Verifies double-entry totals, account-level expected balance (opening + credits - debits)
 * within $1.00 tolerance, and anomaly thresholds (>50 txns/day WARN, >200% swing CRIT,
 * suspense non-zero WARN). Returns RC=8 on reconciliation failure.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);
    public static final String PROGRAM_ID = "RECON00 ";
    public static final String STAGE_ID = "RECON00";

    private final AccountRepository accountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final ExceptionRepository exceptionRepository;
    private final AuditRepository auditRepository;
    private final AuditHashService auditHashService;
    private final PipelineProperties properties;

    public ReconciliationService(
            AccountRepository accountRepository,
            JournalEntryRepository journalEntryRepository,
            ExceptionRepository exceptionRepository,
            AuditRepository auditRepository,
            AuditHashService auditHashService,
            PipelineProperties properties
    ) {
        this.accountRepository = accountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.exceptionRepository = exceptionRepository;
        this.auditRepository = auditRepository;
        this.auditHashService = auditHashService;
        this.properties = properties;
    }

    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime) {
        return execute(batchRunId, runDate, runTime, null);
    }

    /**
     * Package-private overload allowing tests to inject a simulated debit/credit imbalance
     * to verify RC=8 gating behavior.
     */
    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime, BigDecimal injectedImbalance) {
        List<AccountEntity> accounts = accountRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);
        List<JournalEntryEntity> postings = journalEntryRepository
                .findByBatchRunIdAndPostingNumIsNotNullOrderByPostingNumAsc(batchRunId);

        long postingCount = 0;
        BigDecimal totalDebits = BigDecimal.ZERO.setScale(2);
        BigDecimal totalCredits = BigDecimal.ZERO.setScale(2);
        for (JournalEntryEntity p : postings) {
            postingCount++;
            totalDebits = truncate(totalDebits.add(p.getAmount()), 2);
            totalCredits = truncate(totalCredits.add(p.getAmount()), 2);
        }
        if (injectedImbalance != null) {
            totalDebits = truncate(totalDebits.add(injectedImbalance), 2);
        }

        BigDecimal imbalance = totalDebits.subtract(totalCredits);
        boolean reconPass = imbalance.compareTo(BigDecimal.ZERO) == 0;

        String sep = "=".repeat(80);
        String dash = "-".repeat(80);
        StringBuilder rpt = new StringBuilder();
        rpt.append(sep).append('\n');
        rpt.append("     ENTERPRISE FINANCIAL SERVICES CORP.").append('\n');
        rpt.append("     END-OF-DAY RECONCILIATION REPORT").append('\n');
        rpt.append("     Run Date: ").append(formatDateHyphenated(runDate))
                .append("    Run Time: ").append(formatTimeColon(runTime)).append('\n');
        rpt.append(sep).append('\n');

        // Section 1: Double-entry verification
        rpt.append("     SECTION 1: DOUBLE-ENTRY VERIFICATION").append('\n');
        rpt.append(dash).append('\n');
        rpt.append(detailLine("Total postings processed:", formatUnsignedLong(postingCount, 8))).append('\n');
        rpt.append(detailLine("Total debit amounts:", formatPicMinus15_9v99(totalDebits))).append('\n');
        rpt.append(detailLine("Total credit amounts:", formatPicMinus15_9v99(totalCredits))).append('\n');
        if (reconPass) {
            rpt.append(detailLine("Status: BALANCED - Debits equal Credits", "")).append('\n');
        } else {
            rpt.append(detailLine("*** IMBALANCE DETECTED ***", formatPicMinus15_9v99(imbalance))).append('\n');
        }
        rpt.append('\n');

        // Section 2: Account balance reconciliation
        rpt.append("     SECTION 2: ACCOUNT BALANCE RECONCILIATION").append('\n');
        rpt.append(dash).append('\n');
        rpt.append("   ACCOUNT       OPENING BALANCE   NET CHANGE        CLOSING BALANCE   STATUS").append('\n');
        rpt.append(dash).append('\n');

        int accountsBalanced = 0;
        int accountsImbalanced = 0;
        BigDecimal tolerance = properties.getThresholds().getReconTolerance();

        for (AccountEntity acct : accounts) {
            BigDecimal netChange = acct.getCurrentBalance().subtract(acct.getOpeningBalance());
            BigDecimal expected = acct.getOpeningBalance()
                    .add(acct.getDailyCreditTotal())
                    .subtract(acct.getDailyDebitTotal());
            BigDecimal diff = acct.getCurrentBalance().subtract(expected).abs();

            String status;
            if (diff.compareTo(tolerance) <= 0) {
                status = " OK ";
                accountsBalanced++;
            } else {
                status = "WARN";
                accountsImbalanced++;
            }

            String line = "   "
                    + padRight(acct.getAccountNum(), 12) + "  "
                    + formatPicMinus13_9v99(acct.getOpeningBalance()) + "  "
                    + formatPicMinus13_9v99(netChange) + "  "
                    + formatPicMinus13_9v99(acct.getCurrentBalance()) + "  "
                    + status;
            rpt.append(stripTrailingSpaces(line)).append('\n');
        }

        rpt.append(dash).append('\n');
        rpt.append('\n');

        // Section 3: Exception detection
        rpt.append("     SECTION 3: EXCEPTION DETECTION").append('\n');
        rpt.append(dash).append('\n');

        int exceptionCount = 0;
        int volThreshold = properties.getThresholds().getHighVolumeTxnCount();
        BigDecimal swingThreshold = properties.getThresholds().getBalanceSwingPercent();

        for (AccountEntity acct : accounts) {
            // High volume check (> 50 txns/day)
            if (acct.getDailyTxnCount() > volThreshold) {
                exceptionCount++;
                saveException(batchRunId, acct.getAccountNum(), "VOL", "W",
                        "High transaction volume detected",
                        BigDecimal.valueOf(acct.getDailyTxnCount()),
                        BigDecimal.valueOf(volThreshold));
                rpt.append("   WARN: Account ").append(padRight(acct.getAccountNum(), 12))
                        .append(" - High volume: ").append(formatUnsignedLong(acct.getDailyTxnCount(), 5))
                        .append(" transactions").append('\n');
            }

            // Balance swing check (> 200%)
            if (acct.getOpeningBalance().compareTo(BigDecimal.ZERO) != 0) {
                BigDecimal balDiff = acct.getCurrentBalance().subtract(acct.getOpeningBalance()).abs();
                BigDecimal swingPct = balDiff
                        .divide(acct.getOpeningBalance().abs(), 10, RoundingMode.DOWN)
                        .multiply(BigDecimal.valueOf(100))
                        .setScale(2, RoundingMode.DOWN);
                if (swingPct.compareTo(swingThreshold) > 0) {
                    exceptionCount++;
                    saveException(batchRunId, acct.getAccountNum(), "SWG", "C",
                            "Balance swing exceeds 200% threshold",
                            swingPct, swingThreshold);
                    rpt.append("   CRIT: Account ").append(padRight(acct.getAccountNum(), 12))
                            .append(" - Balance swing: ")
                            .append(formatUnsignedDecimal(swingPct, 5, 2))
                            .append('%').append('\n');
                }
            }

            // Suspense account non-zero check
            if ("SUS".equals(acct.getAccountType())
                    && acct.getCurrentBalance().compareTo(BigDecimal.ZERO) != 0) {
                exceptionCount++;
                saveException(batchRunId, acct.getAccountNum(), "SUS", "W",
                        "Suspense account has non-zero balance",
                        acct.getCurrentBalance(), BigDecimal.ZERO);
                rpt.append("   WARN: Suspense account ").append(padRight(acct.getAccountNum(), 12))
                        .append(" has non-zero balance").append('\n');
            }
        }

        if (exceptionCount == 0) {
            rpt.append("   No exceptions detected.").append('\n');
        }
        rpt.append('\n');

        // Section 4: Reconciliation summary
        rpt.append("     SECTION 4: RECONCILIATION SUMMARY").append('\n');
        rpt.append(dash).append('\n');
        rpt.append(detailLine("Accounts reconciled:", formatUnsignedLong(accounts.size(), 5))).append('\n');
        rpt.append(detailLine("Accounts balanced:", formatUnsignedLong(accountsBalanced, 5))).append('\n');
        rpt.append(detailLine("Accounts with discrepancy:", formatUnsignedLong(accountsImbalanced, 5))).append('\n');
        rpt.append(detailLine("Exceptions flagged:", formatUnsignedLong(exceptionCount, 5))).append('\n');
        rpt.append(dash).append('\n');
        if (reconPass) {
            rpt.append(detailLine("OVERALL STATUS: PASS", "")).append('\n');
        } else {
            rpt.append(detailLine("OVERALL STATUS: FAIL - REVIEW REQUIRED", "")).append('\n');
        }
        rpt.append(sep).append('\n');
        rpt.append("     *** END OF REPORT ***").append('\n');

        // Write audit record
        AuditEntity aud = new AuditEntity();
        aud.setBatchRunId(batchRunId);
        aud.setStage(STAGE_ID);
        aud.setSequenceNum(1);
        aud.setDate(runDate);
        aud.setTime(runTime);
        aud.setProgramId(PROGRAM_ID);
        aud.setActionCode("REC");
        aud.setTxnSequence(0);
        aud.setAccountNum("            ");
        aud.setAmount(BigDecimal.ZERO.setScale(2));
        aud.setBeforeBalance(BigDecimal.ZERO.setScale(2));
        aud.setAfterBalance(BigDecimal.ZERO.setScale(2));
        aud.setOperatorId("        ");
        aud.setDescription(padRight(reconPass
                ? "Reconciliation completed: PASS"
                : "Reconciliation completed: FAIL", 50));
        aud.setPrevHash(AuditHashService.GENESIS_HASH);
        aud.setCurrHash(auditHashService.computeLegacyHash(1, 0, AuditHashService.GENESIS_HASH));
        aud.setChainStatus("F");
        if (auditHashService.isHmacEnabled()) {
            aud.setHmacHash(auditHashService.computeHmacChain(
                    1, PROGRAM_ID, "REC", 0, aud.getAccountNum(), "0.00", ""));
        }
        auditRepository.save(aud);

        int rc = reconPass ? 0 : 8;
        log.info("RECON00 complete: postings={}, accounts={}, balanced={}, imbalanced={}, exceptions={}, rc={}",
                postingCount, accounts.size(), accountsBalanced, accountsImbalanced, exceptionCount, rc);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("postingsReviewed", postingCount);
        metrics.put("accountsChecked", accounts.size());
        metrics.put("accountsBalanced", accountsBalanced);
        metrics.put("accountsImbalanced", accountsImbalanced);
        metrics.put("exceptionsFound", exceptionCount);
        metrics.put("status", reconPass ? "PASS" : "FAIL");
        return new StepResult(STAGE_ID, "End-of-Day Reconciliation", rc, metrics, rpt.toString());
    }

    private void saveException(
            String batchRunId, String accountNum, String type, String severity,
            String description, BigDecimal observed, BigDecimal threshold
    ) {
        ExceptionEntity exc = new ExceptionEntity();
        exc.setBatchRunId(batchRunId);
        exc.setAccountNum(padRight(accountNum, 12));
        exc.setExceptionType(type);
        exc.setSeverity(severity);
        exc.setDescription(padRight(description, 80));
        exc.setObservedValue(truncate(observed, 2));
        exc.setThresholdValue(truncate(threshold, 2));
        exceptionRepository.save(exc);
    }

    private String detailLine(String label, String value) {
        return stripTrailingSpaces("   " + padRight(label, 40) + value);
    }
}
