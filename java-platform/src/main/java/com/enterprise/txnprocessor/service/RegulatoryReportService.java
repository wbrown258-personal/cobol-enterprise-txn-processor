package com.enterprise.txnprocessor.service;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 5: Regulatory Report Generator (replaces REGRPT00.cbl).
 *
 * Generates:
 *   1. Daily Transaction Summary
 *   2. Capital Adequacy Ratio (Basel III) — NOTE: Tier 1 capital is hardcoded as 10% of
 *      total assets (demo-grade calculation preserved for COBOL parity; see MIGRATION.md).
 *   3. Large Transaction Report (BSA/AML >= $10,000, max 500 entries)
 *   4. Risk Concentration Analysis (top 10 accounts by RWA + sector concentration)
 *
 * Always returns RC=0 for exact COBOL parity.
 */
@Service
public class RegulatoryReportService {

    private static final Logger log = LoggerFactory.getLogger(RegulatoryReportService.class);
    public static final String PROGRAM_ID = "REGRPT00";
    private static final BigDecimal DEMO_TIER1_FACTOR = new BigDecimal("0.10");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final AuditRepository auditRepository;
    private final AuditHashService auditHashService;
    private final PipelineProperties properties;

    public RegulatoryReportService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            AuditRepository auditRepository,
            AuditHashService auditHashService,
            PipelineProperties properties
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.auditRepository = auditRepository;
        this.auditHashService = auditHashService;
        this.properties = properties;
    }

    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime) {
        List<TransactionEntity> processedTxns = transactionRepository
                .findByBatchRunIdAndStatusOrderByLineOrderAsc(batchRunId, "C");
        List<AccountEntity> accounts = accountRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);

        long totalCount = 0;
        BigDecimal totalValue = BigDecimal.ZERO.setScale(2);
        Map<String, Long> typeCounts = new LinkedHashMap<>();
        Map<String, BigDecimal> typeValues = new LinkedHashMap<>();
        for (String t : List.of("DEP", "WDR", "XFR", "FEE", "INT", "ADJ")) {
            typeCounts.put(t, 0L);
            typeValues.put(t, BigDecimal.ZERO.setScale(2));
        }

        BigDecimal largeThreshold = properties.getThresholds().getLargeTransactionThreshold();
        int maxLarge = properties.getThresholds().getLargeTransactionMaxEntries();
        List<TransactionEntity> largeTxns = new ArrayList<>();

        for (TransactionEntity txn : processedTxns) {
            totalCount++;
            totalValue = truncate(totalValue.add(txn.getAmount()), 2);
            typeCounts.computeIfPresent(txn.getType(), (k, v) -> v + 1);
            typeValues.computeIfPresent(txn.getType(), (k, v) -> truncate(v.add(txn.getAmount()), 2));

            if (txn.getAmount().compareTo(largeThreshold) >= 0 && largeTxns.size() < maxLarge) {
                largeTxns.add(txn);
            }
        }

        // Risk & sector analysis
        BigDecimal totalAssets = BigDecimal.ZERO.setScale(2);
        BigDecimal totalRwa = BigDecimal.ZERO.setScale(2);
        List<RiskEntry> riskEntries = new ArrayList<>();
        Map<String, SectorAccum> sectors = new LinkedHashMap<>();

        for (AccountEntity acct : accounts) {
            BigDecimal weighted = BigDecimal.ZERO.setScale(2);
            if (acct.getCurrentBalance().compareTo(BigDecimal.ZERO) > 0) {
                weighted = acct.getCurrentBalance().multiply(acct.getRiskWeight())
                        .setScale(2, RoundingMode.DOWN);
                totalAssets = truncate(totalAssets.add(acct.getCurrentBalance()), 2);
                totalRwa = truncate(totalRwa.add(weighted), 2);
            }
            riskEntries.add(new RiskEntry(
                    acct.getAccountNum(), acct.getCurrentBalance(),
                    acct.getRiskWeight(), weighted, acct.getSectorCode()
            ));

            SectorAccum sa = sectors.computeIfAbsent(acct.getSectorCode(), SectorAccum::new);
            if (acct.getCurrentBalance().compareTo(BigDecimal.ZERO) > 0) {
                sa.totalBalance = truncate(sa.totalBalance.add(acct.getCurrentBalance()), 2);
            }
            sa.accountCount++;
        }

        // Demo-grade Basel III Tier 1 Capital = 10% of total assets (COBOL lines 365-367)
        BigDecimal tier1Capital = totalAssets.multiply(DEMO_TIER1_FACTOR).setScale(2, RoundingMode.DOWN);
        BigDecimal carRatio = totalRwa.compareTo(BigDecimal.ZERO) > 0
                ? tier1Capital.divide(totalRwa, 4, RoundingMode.DOWN)
                : BigDecimal.ZERO.setScale(4, RoundingMode.DOWN);
        BigDecimal leverageRatio = totalAssets.compareTo(BigDecimal.ZERO) > 0
                ? tier1Capital.divide(totalAssets, 4, RoundingMode.DOWN)
                : BigDecimal.ZERO.setScale(4, RoundingMode.DOWN);
        boolean carCompliant = carRatio.compareTo(properties.getThresholds().getBaselMinCar()) >= 0;

        // Sort risk entries descending by weighted amount (stable sort matches COBOL bubble sort)
        riskEntries.sort((a, b) -> b.weightedAmount.compareTo(a.weightedAmount));

        String report = buildReport(
                runDate, runTime, totalCount, totalValue, typeCounts, typeValues,
                tier1Capital, totalAssets, totalRwa, carRatio, carCompliant, leverageRatio,
                largeTxns, riskEntries, sectors
        );

        // Audit record
        AuditEntity aud = new AuditEntity();
        aud.setBatchRunId(batchRunId);
        aud.setStage(PROGRAM_ID);
        aud.setSequenceNum(1);
        aud.setDate(runDate);
        aud.setTime(runTime);
        aud.setProgramId(PROGRAM_ID);
        aud.setActionCode("RPT");
        aud.setTxnSequence(0);
        aud.setAccountNum("            ");
        aud.setAmount(BigDecimal.ZERO.setScale(2));
        aud.setBeforeBalance(BigDecimal.ZERO.setScale(2));
        aud.setAfterBalance(BigDecimal.ZERO.setScale(2));
        aud.setOperatorId("        ");
        aud.setDescription(padRight("Regulatory reports generated successfully", 50));
        aud.setPrevHash(AuditHashService.GENESIS_HASH);
        aud.setCurrHash(auditHashService.computeLegacyHash(1, 0, AuditHashService.GENESIS_HASH));
        aud.setChainStatus("F");
        if (auditHashService.isHmacEnabled()) {
            aud.setHmacHash(auditHashService.computeHmacChain(
                    1, PROGRAM_ID, "RPT", 0, aud.getAccountNum(), "0.00", ""));
        }
        auditRepository.save(aud);

        log.info("REGRPT00 complete: txnsAnalyzed={}, largeTxns={}, accounts={}, sectors={}, car={}, compliant={}",
                totalCount, largeTxns.size(), accounts.size(), sectors.size(), carRatio, carCompliant);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("transactionsAnalyzed", totalCount);
        metrics.put("largeTransactions", largeTxns.size());
        metrics.put("accountsAssessed", accounts.size());
        metrics.put("sectorsTracked", sectors.size());
        metrics.put("tier1CapitalDemoGrade", tier1Capital);
        metrics.put("totalAssets", totalAssets);
        metrics.put("totalRwa", totalRwa);
        metrics.put("carRatio", carRatio);
        metrics.put("carCompliant", carCompliant);
        metrics.put("leverageRatio", leverageRatio);
        return new StepResult(PROGRAM_ID, "Regulatory Report Generation", 0, metrics, report);
    }

    private String buildReport(
            String runDate, String runTime,
            long totalCount, BigDecimal totalValue,
            Map<String, Long> typeCounts, Map<String, BigDecimal> typeValues,
            BigDecimal tier1Capital, BigDecimal totalAssets, BigDecimal totalRwa,
            BigDecimal carRatio, boolean carCompliant, BigDecimal leverageRatio,
            List<TransactionEntity> largeTxns,
            List<RiskEntry> riskEntries,
            Map<String, SectorAccum> sectors
    ) {
        String sep = "=".repeat(80);
        String dash = "-".repeat(80);
        StringBuilder sb = new StringBuilder();

        sb.append(sep).append('\n');
        sb.append("     ENTERPRISE FINANCIAL SERVICES CORP.").append('\n');
        sb.append("     REGULATORY COMPLIANCE REPORT SUITE").append('\n');
        sb.append("     Report Date: ").append(formatDateHyphenated(runDate))
                .append("    Generated: ").append(formatTimeColon(runTime)).append('\n');
        sb.append(sep).append('\n');

        // Report 1: Daily Transaction Summary
        sb.append('\n');
        sb.append("     REPORT 1: DAILY TRANSACTION SUMMARY").append('\n');
        sb.append(dash).append('\n');
        sb.append("     Type                       Count          Value").append('\n');
        sb.append(dash).append('\n');
        sb.append(summaryLine("Deposits (DEP)", typeCounts.get("DEP"), typeValues.get("DEP"))).append('\n');
        sb.append(summaryLine("Withdrawals (WDR)", typeCounts.get("WDR"), typeValues.get("WDR"))).append('\n');
        sb.append(summaryLine("Transfers (XFR)", typeCounts.get("XFR"), typeValues.get("XFR"))).append('\n');
        sb.append(summaryLine("Fees (FEE)", typeCounts.get("FEE"), typeValues.get("FEE"))).append('\n');
        sb.append(summaryLine("Interest (INT)", typeCounts.get("INT"), typeValues.get("INT"))).append('\n');
        sb.append(summaryLine("Adjustments (ADJ)", typeCounts.get("ADJ"), typeValues.get("ADJ"))).append('\n');
        sb.append(dash).append('\n');
        sb.append(summaryLine("TOTAL", totalCount, totalValue)).append('\n');

        // Report 2: Capital Adequacy (Basel III)
        sb.append('\n').append('\n');
        sb.append("     REPORT 2: CAPITAL ADEQUACY (BASEL III)").append('\n');
        sb.append(dash).append('\n');
        sb.append(summaryLine("Tier 1 Capital:", 0, tier1Capital)).append('\n');
        sb.append(summaryLine("Total Assets:", 0, totalAssets)).append('\n');
        sb.append(summaryLine("Risk-Weighted Assets (RWA):", 0, totalRwa)).append('\n');
        sb.append(dash).append('\n');
        sb.append("     Capital Adequacy Ratio: ").append(formatPic9_3V9_4(carRatio)).append('\n');
        if (carCompliant) {
            sb.append("     Status: COMPLIANT (minimum 8.00% required)").append('\n');
        } else {
            sb.append("     *** NON-COMPLIANT *** (below 8.00% minimum)").append('\n');
        }
        sb.append("     Leverage Ratio:         ").append(formatPic9_3V9_4(leverageRatio)).append('\n');

        // Report 3: Large Transaction Report (BSA/AML)
        sb.append('\n').append('\n');
        sb.append("     REPORT 3: LARGE TRANSACTION REPORT (BSA/AML - Threshold: $10,000)").append('\n');
        sb.append(dash).append('\n');
        sb.append("     SEQ NUM     TYP  SOURCE ACCT     TARGET ACCT                 AMOUNT    DATE").append('\n');
        sb.append(dash).append('\n');
        if (largeTxns.isEmpty()) {
            sb.append("     No large transactions to report.").append('\n');
        } else {
            for (TransactionEntity lt : largeTxns) {
                String line = "     "
                        + formatUnsignedLong(lt.getSequenceNum(), 10) + "  "
                        + padRight(lt.getType(), 3) + "  "
                        + padRight(lt.getSourceAccount(), 12) + "  "
                        + padRight(lt.getTargetAccount(), 12) + "  "
                        + formatPicCurrency18(lt.getAmount()) + "  "
                        + formatDateHyphenated(lt.getDate());
                sb.append(stripTrailingSpaces(line)).append('\n');
            }
        }
        sb.append(dash).append('\n');
        sb.append("     Total large transactions: ").append(formatUnsignedLong(largeTxns.size(), 5)).append('\n');

        // Report 4: Risk Concentration Analysis
        sb.append('\n').append('\n');
        sb.append("     REPORT 4: RISK CONCENTRATION ANALYSIS").append('\n');
        sb.append(dash).append('\n');
        sb.append("     TOP 10 ACCOUNTS BY RISK-WEIGHTED EXPOSURE").append('\n');
        sb.append("     Rank  Account                Balance  Wgt              Weighted  Sector").append('\n');
        sb.append(dash).append('\n');

        int topN = Math.min(10, riskEntries.size());
        for (int i = 0; i < topN; i++) {
            RiskEntry r = riskEntries.get(i);
            String line = "     "
                    + formatPicZInt(i + 1, 2) + "  "
                    + padRight(r.accountNum, 12) + "  "
                    + formatPicCurrency18(r.balance) + "  "
                    + formatPic9v99(r.riskWeight) + "  "
                    + formatPicCurrency18(r.weightedAmount) + "  "
                    + padRight(r.sectorCode, 4);
            sb.append(stripTrailingSpaces(line)).append('\n');
        }

        sb.append('\n');
        sb.append("     SECTOR CONCENTRATION").append('\n');
        sb.append("     Code       Total Balance      Accounts  Concentration").append('\n');
        sb.append(dash).append('\n');
        for (SectorAccum sa : sectors.values()) {
            BigDecimal pct = totalAssets.compareTo(BigDecimal.ZERO) > 0
                    ? sa.totalBalance.divide(totalAssets, 10, RoundingMode.DOWN)
                            .multiply(BigDecimal.valueOf(100))
                            .setScale(2, RoundingMode.DOWN)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
            String line = "     "
                    + padRight(sa.code, 4) + "     "
                    + formatPicCurrency18(sa.totalBalance) + "     "
                    + formatPicZInt(sa.accountCount, 5) + "     "
                    + formatPicZZ9v99(pct) + "%";
            sb.append(stripTrailingSpaces(line)).append('\n');
        }

        // Footer
        sb.append('\n');
        sb.append(sep).append('\n');
        sb.append("     DISCLAIMER: This report is generated for regulatory compliance purposes.").append('\n');
        sb.append("     All figures are subject to independent verification and audit.").append('\n');
        sb.append(sep).append('\n');
        sb.append("     *** END OF REPORT ***").append('\n');
        return sb.toString();
    }

    private String summaryLine(String label, long count, BigDecimal value) {
        return stripTrailingSpaces("     "
                + padRight(label, 35)
                + formatPicZInt(count, 8)
                + "     "
                + formatPicCurrency18(value));
    }

    private record RiskEntry(
            String accountNum, BigDecimal balance, BigDecimal riskWeight,
            BigDecimal weightedAmount, String sectorCode
    ) {}

    private static final class SectorAccum {
        final String code;
        BigDecimal totalBalance = BigDecimal.ZERO.setScale(2);
        int accountCount = 0;

        SectorAccum(String code) {
            this.code = code;
        }
    }
}
