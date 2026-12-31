package com.enterprise.txnprocessor.entity;

import com.enterprise.txnprocessor.domain.AccountRecord;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "accounts", indexes = {
    @Index(name = "idx_accounts_run_num", columnList = "batch_run_id, account_num", unique = true)
})
public class AccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    @Column(name = "line_order", nullable = false)
    private int lineOrder;

    @Column(name = "account_num", length = 12, nullable = false)
    private String accountNum;

    @Column(name = "account_name", length = 30, nullable = false)
    private String accountName;

    @Column(name = "account_type", length = 3, nullable = false)
    private String accountType;

    @Column(name = "tier", length = 1, nullable = false)
    private String tier;

    @Column(name = "status", length = 1, nullable = false)
    private String status;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Column(name = "opening_balance", precision = 15, scale = 2, nullable = false)
    private BigDecimal openingBalance;

    @Column(name = "current_balance", precision = 15, scale = 2, nullable = false)
    private BigDecimal currentBalance;

    @Column(name = "daily_debit_total", precision = 15, scale = 2, nullable = false)
    private BigDecimal dailyDebitTotal;

    @Column(name = "daily_credit_total", precision = 15, scale = 2, nullable = false)
    private BigDecimal dailyCreditTotal;

    @Column(name = "daily_txn_count", nullable = false)
    private int dailyTxnCount;

    @Column(name = "daily_xfr_total", precision = 15, scale = 2, nullable = false)
    private BigDecimal dailyXfrTotal;

    @Column(name = "daily_xfr_limit", precision = 15, scale = 2, nullable = false)
    private BigDecimal dailyXfrLimit;

    @Column(name = "overdraft_limit", precision = 15, scale = 2, nullable = false)
    private BigDecimal overdraftLimit;

    @Column(name = "risk_weight", precision = 5, scale = 2, nullable = false)
    private BigDecimal riskWeight;

    @Column(name = "sector_code", length = 4, nullable = false)
    private String sectorCode;

    @Column(name = "open_date", length = 8, nullable = false)
    private String openDate;

    @Column(name = "last_txn_date", length = 8, nullable = false)
    private String lastTxnDate;

    @Column(name = "branch_code", length = 6, nullable = false)
    private String branchCode;

    public static AccountEntity fromRecord(String batchRunId, int lineOrder, AccountRecord r) {
        AccountEntity e = new AccountEntity();
        e.batchRunId = batchRunId;
        e.lineOrder = lineOrder;
        e.accountNum = r.accountNum();
        e.accountName = r.accountName();
        e.accountType = r.accountType();
        e.tier = r.tier();
        e.status = r.status();
        e.currency = r.currency();
        e.openingBalance = r.openingBalance();
        e.currentBalance = r.currentBalance();
        e.dailyDebitTotal = r.dailyDebitTotal();
        e.dailyCreditTotal = r.dailyCreditTotal();
        e.dailyTxnCount = r.dailyTxnCount();
        e.dailyXfrTotal = r.dailyXfrTotal();
        e.dailyXfrLimit = r.dailyXfrLimit();
        e.overdraftLimit = r.overdraftLimit();
        e.riskWeight = r.riskWeight();
        e.sectorCode = r.sectorCode();
        e.openDate = r.openDate();
        e.lastTxnDate = r.lastTxnDate();
        e.branchCode = r.branchCode();
        return e;
    }

    public AccountRecord toRecord() {
        return new AccountRecord(
                accountNum, accountName, accountType, tier, status, currency,
                openingBalance, currentBalance, dailyDebitTotal, dailyCreditTotal,
                dailyTxnCount, dailyXfrTotal, dailyXfrLimit, overdraftLimit,
                riskWeight, sectorCode, openDate, lastTxnDate, branchCode
        );
    }

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public int getLineOrder() { return lineOrder; }
    public void setLineOrder(int lineOrder) { this.lineOrder = lineOrder; }
    public String getAccountNum() { return accountNum; }
    public void setAccountNum(String accountNum) { this.accountNum = accountNum; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }
    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }
    public String getTier() { return tier; }
    public void setTier(String tier) { this.tier = tier; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getOpeningBalance() { return openingBalance; }
    public void setOpeningBalance(BigDecimal openingBalance) { this.openingBalance = openingBalance; }
    public BigDecimal getCurrentBalance() { return currentBalance; }
    public void setCurrentBalance(BigDecimal currentBalance) { this.currentBalance = currentBalance; }
    public BigDecimal getDailyDebitTotal() { return dailyDebitTotal; }
    public void setDailyDebitTotal(BigDecimal dailyDebitTotal) { this.dailyDebitTotal = dailyDebitTotal; }
    public BigDecimal getDailyCreditTotal() { return dailyCreditTotal; }
    public void setDailyCreditTotal(BigDecimal dailyCreditTotal) { this.dailyCreditTotal = dailyCreditTotal; }
    public int getDailyTxnCount() { return dailyTxnCount; }
    public void setDailyTxnCount(int dailyTxnCount) { this.dailyTxnCount = dailyTxnCount; }
    public BigDecimal getDailyXfrTotal() { return dailyXfrTotal; }
    public void setDailyXfrTotal(BigDecimal dailyXfrTotal) { this.dailyXfrTotal = dailyXfrTotal; }
    public BigDecimal getDailyXfrLimit() { return dailyXfrLimit; }
    public void setDailyXfrLimit(BigDecimal dailyXfrLimit) { this.dailyXfrLimit = dailyXfrLimit; }
    public BigDecimal getOverdraftLimit() { return overdraftLimit; }
    public void setOverdraftLimit(BigDecimal overdraftLimit) { this.overdraftLimit = overdraftLimit; }
    public BigDecimal getRiskWeight() { return riskWeight; }
    public void setRiskWeight(BigDecimal riskWeight) { this.riskWeight = riskWeight; }
    public String getSectorCode() { return sectorCode; }
    public void setSectorCode(String sectorCode) { this.sectorCode = sectorCode; }
    public String getOpenDate() { return openDate; }
    public void setOpenDate(String openDate) { this.openDate = openDate; }
    public String getLastTxnDate() { return lastTxnDate; }
    public void setLastTxnDate(String lastTxnDate) { this.lastTxnDate = lastTxnDate; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
}
