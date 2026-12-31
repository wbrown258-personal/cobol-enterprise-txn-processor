package com.enterprise.txnprocessor.entity;

import com.enterprise.txnprocessor.domain.JournalEntry;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "journal_entries", indexes = {
    @Index(name = "idx_jrn_run", columnList = "batch_run_id")
})
public class JournalEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    @Column(name = "entry_num", nullable = false)
    private long entryNum;

    @Column(name = "txn_sequence", nullable = false)
    private long txnSequence;

    @Column(name = "entry_date", length = 8, nullable = false)
    private String date;

    @Column(name = "entry_time", length = 6, nullable = false)
    private String time;

    @Column(name = "debit_account", length = 12, nullable = false)
    private String debitAccount;

    @Column(name = "credit_account", length = 12, nullable = false)
    private String creditAccount;

    @Column(name = "amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "entry_type", length = 3, nullable = false)
    private String entryType;

    @Column(name = "description", length = 40, nullable = false)
    private String description;

    @Column(name = "program_id", length = 8, nullable = false)
    private String programId;

    @Column(name = "status", length = 1, nullable = false)
    private String status;

    @Column(name = "posting_num")
    private Long postingNum;

    public JournalEntry toRecord() {
        return new JournalEntry(
                entryNum, txnSequence, date, time, debitAccount, creditAccount,
                amount, entryType, description, programId, status
        );
    }

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public long getEntryNum() { return entryNum; }
    public void setEntryNum(long entryNum) { this.entryNum = entryNum; }
    public long getTxnSequence() { return txnSequence; }
    public void setTxnSequence(long txnSequence) { this.txnSequence = txnSequence; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }
    public String getDebitAccount() { return debitAccount; }
    public void setDebitAccount(String debitAccount) { this.debitAccount = debitAccount; }
    public String getCreditAccount() { return creditAccount; }
    public void setCreditAccount(String creditAccount) { this.creditAccount = creditAccount; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getEntryType() { return entryType; }
    public void setEntryType(String entryType) { this.entryType = entryType; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getProgramId() { return programId; }
    public void setProgramId(String programId) { this.programId = programId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getPostingNum() { return postingNum; }
    public void setPostingNum(Long postingNum) { this.postingNum = postingNum; }
}
