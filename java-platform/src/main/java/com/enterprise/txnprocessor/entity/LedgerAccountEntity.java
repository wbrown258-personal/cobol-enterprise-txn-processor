package com.enterprise.txnprocessor.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ledger_accounts", indexes = {
    @Index(name = "idx_ledger_run_acct", columnList = "batch_run_id, account_num", unique = true)
})
public class LedgerAccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    @Column(name = "line_order", nullable = false)
    private int lineOrder;

    @Column(name = "account_num", length = 12, nullable = false)
    private String accountNum;

    @Column(name = "total_debit", precision = 17, scale = 2, nullable = false)
    private BigDecimal totalDebit;

    @Column(name = "total_credit", precision = 17, scale = 2, nullable = false)
    private BigDecimal totalCredit;

    @Column(name = "net_balance", precision = 17, scale = 2, nullable = false)
    private BigDecimal netBalance;

    @Column(name = "posting_count", nullable = false)
    private int postingCount;

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public int getLineOrder() { return lineOrder; }
    public void setLineOrder(int lineOrder) { this.lineOrder = lineOrder; }
    public String getAccountNum() { return accountNum; }
    public void setAccountNum(String accountNum) { this.accountNum = accountNum; }
    public BigDecimal getTotalDebit() { return totalDebit; }
    public void setTotalDebit(BigDecimal totalDebit) { this.totalDebit = totalDebit; }
    public BigDecimal getTotalCredit() { return totalCredit; }
    public void setTotalCredit(BigDecimal totalCredit) { this.totalCredit = totalCredit; }
    public BigDecimal getNetBalance() { return netBalance; }
    public void setNetBalance(BigDecimal netBalance) { this.netBalance = netBalance; }
    public int getPostingCount() { return postingCount; }
    public void setPostingCount(int postingCount) { this.postingCount = postingCount; }
}
