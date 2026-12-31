package com.enterprise.txnprocessor.entity;

import com.enterprise.txnprocessor.domain.TransactionRecord;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "transactions", indexes = {
    @Index(name = "idx_txn_run_status", columnList = "batch_run_id, status"),
    @Index(name = "idx_txn_run_seq", columnList = "batch_run_id, sequence_num")
})
public class TransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    @Column(name = "line_order", nullable = false)
    private int lineOrder;

    @Column(name = "sequence_num", nullable = false)
    private long sequenceNum;

    @Column(name = "txn_date", length = 8, nullable = false)
    private String date;

    @Column(name = "txn_time", length = 6, nullable = false)
    private String time;

    @Column(name = "txn_type", length = 3, nullable = false)
    private String type;

    @Column(name = "source_account", length = 12, nullable = false)
    private String sourceAccount;

    @Column(name = "target_account", length = 12, nullable = false)
    private String targetAccount;

    /** Preserves the pre-processing input amount even when FEE/INT overwrites {@link #amount}. */
    @Column(name = "original_amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal originalAmount;

    /** Active transaction amount (overwritten for FEE and INT per COBOL parity). */
    @Column(name = "amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Column(name = "description", length = 40, nullable = false)
    private String description;

    @Column(name = "operator_id", length = 8, nullable = false)
    private String operatorId;

    @Column(name = "branch_code", length = 6, nullable = false)
    private String branchCode;

    @Column(name = "reason_code", length = 4, nullable = false)
    private String reasonCode;

    @Column(name = "status", length = 1, nullable = false)
    private String status;

    @Column(name = "error_code", length = 3, nullable = false)
    private String errorCode;

    @Column(name = "batch_id", nullable = false)
    private int batchId;

    @Column(name = "checksum", length = 16, nullable = false)
    private String checksum;

    @Column(name = "sequence_seen", nullable = false, columnDefinition = "boolean default false")
    private boolean sequenceSeen;

    public static TransactionEntity fromRecord(String batchRunId, int lineOrder, TransactionRecord r) {
        TransactionEntity e = new TransactionEntity();
        e.batchRunId = batchRunId;
        e.lineOrder = lineOrder;
        e.sequenceNum = r.sequenceNum();
        e.date = r.date();
        e.time = r.time();
        e.type = r.type();
        e.sourceAccount = r.sourceAccount();
        e.targetAccount = r.targetAccount();
        e.originalAmount = r.amount();
        e.amount = r.amount();
        e.currency = r.currency();
        e.description = r.description();
        e.operatorId = r.operatorId();
        e.branchCode = r.branchCode();
        e.reasonCode = r.reasonCode();
        e.status = r.status();
        e.errorCode = r.errorCode();
        e.batchId = r.batchId();
        e.checksum = r.checksum();
        return e;
    }

    public TransactionRecord toRecord() {
        return new TransactionRecord(
                sequenceNum, date, time, type, sourceAccount, targetAccount,
                amount, currency, description, operatorId, branchCode, reasonCode,
                status, errorCode, batchId, checksum
        );
    }

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public int getLineOrder() { return lineOrder; }
    public void setLineOrder(int lineOrder) { this.lineOrder = lineOrder; }
    public long getSequenceNum() { return sequenceNum; }
    public void setSequenceNum(long sequenceNum) { this.sequenceNum = sequenceNum; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getSourceAccount() { return sourceAccount; }
    public void setSourceAccount(String sourceAccount) { this.sourceAccount = sourceAccount; }
    public String getTargetAccount() { return targetAccount; }
    public void setTargetAccount(String targetAccount) { this.targetAccount = targetAccount; }
    public BigDecimal getOriginalAmount() { return originalAmount; }
    public void setOriginalAmount(BigDecimal originalAmount) { this.originalAmount = originalAmount; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getOperatorId() { return operatorId; }
    public void setOperatorId(String operatorId) { this.operatorId = operatorId; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public String getReasonCode() { return reasonCode; }
    public void setReasonCode(String reasonCode) { this.reasonCode = reasonCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String errorCode) { this.errorCode = errorCode; }
    public int getBatchId() { return batchId; }
    public void setBatchId(int batchId) { this.batchId = batchId; }
    public String getChecksum() { return checksum; }
    public void setChecksum(String checksum) { this.checksum = checksum; }
    public boolean isSequenceSeen() { return sequenceSeen; }
    public void setSequenceSeen(boolean sequenceSeen) { this.sequenceSeen = sequenceSeen; }
}
