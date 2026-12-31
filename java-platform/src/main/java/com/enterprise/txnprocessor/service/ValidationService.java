package com.enterprise.txnprocessor.service;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.entity.ErrorEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.repository.ErrorRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.math.BigDecimal;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 1: Input Validation (replaces TXNVAL00.cbl).
 *
 * Uses the database for account lookups and duplicate sequence-number detection
 * so the service is horizontally safe with no in-memory-only state.
 */
@Service
public class ValidationService {

    private static final Logger log = LoggerFactory.getLogger(ValidationService.class);
    public static final String PROGRAM_ID = "TXNVAL00";
    private static final Set<String> VALID_TYPES = Set.of("DEP", "WDR", "XFR", "FEE", "INT", "ADJ");
    private static final Set<String> VALID_CURRENCIES = Set.of("USD", "EUR", "GBP", "JPY", "CAD", "CHF");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final ErrorRepository errorRepository;
    private final AuditRepository auditRepository;
    private final AuditHashService auditHashService;
    private final PipelineProperties properties;

    public ValidationService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            ErrorRepository errorRepository,
            AuditRepository auditRepository,
            AuditHashService auditHashService,
            PipelineProperties properties
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.errorRepository = errorRepository;
        this.auditRepository = auditRepository;
        this.auditHashService = auditHashService;
        this.properties = properties;
    }

    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime) {
        List<TransactionEntity> transactions = transactionRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);

        long totalRead = 0;
        long totalValid = 0;
        long totalInvalid = 0;
        long errorSeq = 0;
        long auditSeq = 0;
        String prevHash = AuditHashService.GENESIS_HASH;
        String prevHmac = "";
        List<ErrorEntity> errorRecords = new ArrayList<>();

        for (TransactionEntity txn : transactions) {
            totalRead++;
            ValidationError error = validateTransaction(batchRunId, txn);

            if (error == null) {
                txn.setStatus("V");
                txn.setErrorCode("   ");
                transactionRepository.saveAndFlush(txn);
                totalValid++;

                auditSeq++;
                AuditEntity aud = buildAudit(batchRunId, auditSeq, runDate, runTime, "VAL", txn,
                        "Transaction validated successfully", prevHash, prevHmac);
                prevHash = aud.getCurrHash();
                prevHmac = aud.getHmacHash() != null ? aud.getHmacHash() : "";
                auditRepository.save(aud);
            } else {
                txn.setStatus("R");
                txn.setErrorCode(error.code);
                transactionRepository.saveAndFlush(txn);
                totalInvalid++;

                errorSeq++;
                ErrorEntity err = new ErrorEntity();
                err.setBatchRunId(batchRunId);
                err.setSequenceNum(errorSeq);
                err.setTxnSequence(txn.getSequenceNum());
                err.setDate(runDate);
                err.setTime(runTime);
                err.setCode(error.code);
                err.setSeverity(error.severity);
                err.setProgramId(PROGRAM_ID);
                err.setDescription(padRight(error.description, 50));
                err.setSourceAccount(padRight(txn.getSourceAccount(), 12));
                err.setTargetAccount(padRight(txn.getTargetAccount(), 12));
                err.setAmount(txn.getAmount());
                err.setOriginalType(padRight(txn.getType(), 3));
                err.setReprocessFlag(error.reprocessFlag);
                errorRepository.save(err);
                errorRecords.add(err);

                auditSeq++;
                String descPrefix = padRight(error.description, 50).substring(0, 35);
                String audDesc = "Rejected: " + error.code + " - " + descPrefix;
                AuditEntity aud = buildAudit(batchRunId, auditSeq, runDate, runTime, "REJ", txn,
                        audDesc, prevHash, prevHmac);
                prevHash = aud.getCurrHash();
                prevHmac = aud.getHmacHash() != null ? aud.getHmacHash() : "";
                auditRepository.save(aud);
            }
        }

        String report = buildErrorReport(runDate, runTime, errorRecords, totalRead, totalValid, totalInvalid);
        int rc = totalInvalid > 0 ? 4 : 0;

        log.info("TXNVAL00 complete: read={}, valid={}, rejected={}, rc={}", totalRead, totalValid, totalInvalid, rc);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("recordsRead", totalRead);
        metrics.put("recordsValid", totalValid);
        metrics.put("recordsRejected", totalInvalid);
        return new StepResult(PROGRAM_ID, "Input Validation", rc, metrics, report);
    }

    private ValidationError validateTransaction(String batchRunId, TransactionEntity txn) {
        // 4100-VALIDATE-TYPE
        if (!VALID_TYPES.contains(txn.getType())) {
            return new ValidationError("E07", "E", "Invalid transaction type code", "N");
        }

        // 4200-VALIDATE-AMOUNT
        if (txn.getAmount() == null || txn.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return new ValidationError("E08", "E", "Transaction amount is zero or invalid", "N");
        }
        if (txn.getAmount().compareTo(properties.getThresholds().getMaxAmount()) > 0) {
            return new ValidationError("E08", "C", "Transaction amount exceeds maximum threshold", "N");
        }

        // 4300-VALIDATE-DATE (COBOL lines 355-374: invalid date emits E08-ZERO)
        if (!isValidDate(txn.getDate())) {
            return new ValidationError("E08", "E", "Transaction amount is zero or invalid", "N");
        }

        // 4400-VALIDATE-ACCOUNTS
        ValidationError srcErr = checkAccount(batchRunId, txn.getSourceAccount(), true);
        if (srcErr != null) {
            return srcErr;
        }
        if ("XFR".equals(txn.getType())) {
            ValidationError tgtErr = checkAccount(batchRunId, txn.getTargetAccount(), false);
            if (tgtErr != null) {
                return tgtErr;
            }
        }

        // 4500-VALIDATE-CURRENCY (COBOL checks ISO list only; does not compare to account currency)
        if (!VALID_CURRENCIES.contains(txn.getCurrency())) {
            return new ValidationError("E05", "E", "Invalid or unsupported currency code", "Y");
        }

        // 4600-CHECK-DUPLICATE (DB-backed, horizontal-safe; recorded before 4700-VALIDATE-BUSINESS-RULES as in COBOL)
        if (transactionRepository.existsByBatchRunIdAndSequenceNumAndSequenceSeenTrue(batchRunId, txn.getSequenceNum())) {
            return new ValidationError("E06", "W", "Duplicate transaction sequence number detected", "N");
        }
        txn.setSequenceSeen(true);

        // 4700-VALIDATE-BUSINESS-RULES (ADJ requires non-blank reason code; COBOL emits E08-ZERO)
        if ("ADJ".equals(txn.getType()) && (txn.getReasonCode() == null || txn.getReasonCode().isBlank())) {
            return new ValidationError("E08", "E", "Transaction amount is zero or invalid", "N");
        }

        return null;
    }

    private ValidationError checkAccount(String batchRunId, String accountNum, boolean isSource) {
        if (accountNum == null || accountNum.isBlank()) {
            return new ValidationError("E01", "E",
                    isSource ? "Invalid or unknown source account number" : "Invalid or unknown target account number",
                    "N");
        }
        Optional<AccountEntity> acct = accountRepository.findByBatchRunIdAndAccountNum(
                batchRunId, padRight(accountNum, 12));
        if (acct.isEmpty()) {
            return new ValidationError("E01", "E",
                    isSource ? "Invalid or unknown source account number" : "Invalid or unknown target account number",
                    "N");
        }
        String status = acct.get().getStatus();
        // Known parity behavior: Frozen ('F') and Closed ('C') rejected; Dormant ('D') allowed.
        if ("F".equals(status) || "C".equals(status)) {
            return new ValidationError("E03", "E", "Account is frozen or closed", "Y");
        }
        return null;
    }

    private boolean isValidDate(String yyyymmdd) {
        if (yyyymmdd == null || yyyymmdd.length() != 8) {
            return false;
        }
        try {
            int yyyy = Integer.parseInt(yyyymmdd.substring(0, 4));
            int mm = Integer.parseInt(yyyymmdd.substring(4, 6));
            int dd = Integer.parseInt(yyyymmdd.substring(6, 8));
            return yyyy >= 2000 && yyyy <= 2099 && mm >= 1 && mm <= 12 && dd >= 1 && dd <= 31;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private AuditEntity buildAudit(
            String batchRunId, long seq, String runDate, String runTime, String action,
            TransactionEntity txn, String description, String prevHash, String prevHmac
    ) {
        AuditEntity aud = new AuditEntity();
        aud.setBatchRunId(batchRunId);
        aud.setStage(PROGRAM_ID);
        aud.setSequenceNum(seq);
        aud.setDate(runDate);
        aud.setTime(runTime);
        aud.setProgramId(PROGRAM_ID);
        aud.setActionCode(action);
        aud.setTxnSequence(txn.getSequenceNum());
        aud.setAccountNum(padRight(txn.getSourceAccount(), 12));
        aud.setAmount(txn.getAmount());
        aud.setBeforeBalance(BigDecimal.ZERO.setScale(2));
        aud.setAfterBalance(BigDecimal.ZERO.setScale(2));
        aud.setOperatorId(padRight(txn.getOperatorId(), 8));
        aud.setDescription(padRight(description, 50));
        aud.setPrevHash(prevHash);
        aud.setCurrHash(auditHashService.computeLegacyHash(seq, txn.getSequenceNum(), prevHash));
        aud.setChainStatus(seq == 1 ? "F" : "V");
        if (auditHashService.isHmacEnabled()) {
            aud.setHmacHash(auditHashService.computeHmacChain(
                    seq, PROGRAM_ID, action, txn.getSequenceNum(),
                    aud.getAccountNum(), txn.getAmount().toPlainString(), prevHmac));
        }
        return aud;
    }

    private String buildErrorReport(
            String runDate, String runTime, List<ErrorEntity> errors,
            long totalRead, long totalValid, long totalInvalid
    ) {
        String sep = "=".repeat(80);
        String dash = "-".repeat(80);
        StringBuilder sb = new StringBuilder();
        sb.append(sep).append('\n');
        sb.append("     ENTERPRISE FINANCIAL SERVICES CORP.").append('\n');
        sb.append("     TRANSACTION VALIDATION ERROR REPORT").append('\n');
        sb.append("     RUN DATE:   ").append(formatDateHyphenated(runDate))
                .append("          RUN TIME:   ").append(formatTimeColon(runTime)).append('\n');
        sb.append(sep).append('\n');
        sb.append(stripTrailingSpaces("     SEQ NUM     TYPE  SOURCE ACCT    AMOUNT            ERROR DESCRIPTION")).append('\n');
        sb.append(dash).append('\n');

        for (ErrorEntity err : errors) {
            String line = "     "
                    + formatUnsignedLong(err.getTxnSequence(), 10)
                    + "  "
                    + padRight(err.getOriginalType(), 3)
                    + "   "
                    + padRight(err.getSourceAccount(), 12)
                    + "   "
                    + formatPicZ12_9v99(err.getAmount())
                    + "  "
                    + padRight(err.getCode(), 3)
                    + "   "
                    + padRight(err.getDescription(), 50);
            sb.append(stripTrailingSpaces(line)).append('\n');
        }

        sb.append(dash).append('\n');
        sb.append(stripTrailingSpaces("     " + padRight("Total transactions read:    ", 30) + formatPicZInt(totalRead, 8))).append('\n');
        sb.append(stripTrailingSpaces("     " + padRight("Validated successfully:      ", 30) + formatPicZInt(totalValid, 8))).append('\n');
        sb.append(stripTrailingSpaces("     " + padRight("Rejected with errors:       ", 30) + formatPicZInt(totalInvalid, 8))).append('\n');
        sb.append(sep).append('\n');
        sb.append("     *** END OF REPORT ***").append('\n');
        return sb.toString();
    }

    private record ValidationError(String code, String severity, String description, String reprocessFlag) {}
}
