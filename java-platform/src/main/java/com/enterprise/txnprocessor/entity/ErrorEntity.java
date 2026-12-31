package com.enterprise.txnprocessor.entity;

import com.enterprise.txnprocessor.domain.ErrorRecord;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "errors", indexes = {
    @Index(name = "idx_errors_run_prog", columnList = "batch_run_id, program_id")
})
public class ErrorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    @Column(name = "sequence_num", nullable = false)
    private long sequenceNum;

    @Column(name = "txn_sequence", nullable = false)
    private long txnSequence;

    @Column(name = "err_date", length = 8, nullable = false)
    private String date;

    @Column(name = "err_time", length = 6, nullable = false)
    private String time;

    @Column(name = "code", length = 3, nullable = false)
    private String code;

    @Column(name = "severity", length = 1, nullable = false)
    private String severity;

    @Column(name = "program_id", length = 8, nullable = false)
    private String programId;

    @Column(name = "description", length = 50, nullable = false)
    private String description;

    @Column(name = "source_account", length = 12, nullable = false)
    private String sourceAccount;

    @Column(name = "target_account", length = 12, nullable = false)
    private String targetAccount;

    @Column(name = "amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "original_type", length = 3, nullable = false)
    private String originalType;

    @Column(name = "reprocess_flag", length = 1, nullable = false)
    private String reprocessFlag;

    public ErrorRecord toRecord() {
        return new ErrorRecord(
                sequenceNum, txnSequence, date, time, code, severity, programId,
                description, sourceAccount, targetAccount, amount, originalType, reprocessFlag
        );
    }

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public long getSequenceNum() { return sequenceNum; }
    public void setSequenceNum(long sequenceNum) { this.sequenceNum = sequenceNum; }
    public long getTxnSequence() { return txnSequence; }
    public void setTxnSequence(long txnSequence) { this.txnSequence = txnSequence; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getProgramId() { return programId; }
    public void setProgramId(String programId) { this.programId = programId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSourceAccount() { return sourceAccount; }
    public void setSourceAccount(String sourceAccount) { this.sourceAccount = sourceAccount; }
    public String getTargetAccount() { return targetAccount; }
    public void setTargetAccount(String targetAccount) { this.targetAccount = targetAccount; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getOriginalType() { return originalType; }
    public void setOriginalType(String originalType) { this.originalType = originalType; }
    public String getReprocessFlag() { return reprocessFlag; }
    public void setReprocessFlag(String reprocessFlag) { this.reprocessFlag = reprocessFlag; }
}
