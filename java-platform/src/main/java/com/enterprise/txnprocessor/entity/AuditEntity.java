package com.enterprise.txnprocessor.entity;

import com.enterprise.txnprocessor.domain.AuditRecord;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "audit_records", indexes = {
    @Index(name = "idx_audit_run_stage", columnList = "batch_run_id, stage, sequence_num")
})
public class AuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    /** Source stage (TXNVAL00, TXNPRC00, LEDGR00, RECON00, REGRPT00) or MASTER for consolidated trail. */
    @Column(name = "stage", length = 16, nullable = false)
    private String stage;

    @Column(name = "sequence_num", nullable = false)
    private long sequenceNum;

    @Column(name = "aud_date", length = 8, nullable = false)
    private String date;

    @Column(name = "aud_time", length = 6, nullable = false)
    private String time;

    @Column(name = "program_id", length = 8, nullable = false)
    private String programId;

    @Column(name = "action_code", length = 3, nullable = false)
    private String actionCode;

    @Column(name = "txn_sequence", nullable = false)
    private long txnSequence;

    @Column(name = "account_num", length = 12, nullable = false)
    private String accountNum;

    @Column(name = "amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "before_balance", precision = 15, scale = 2, nullable = false)
    private BigDecimal beforeBalance;

    @Column(name = "after_balance", precision = 15, scale = 2, nullable = false)
    private BigDecimal afterBalance;

    @Column(name = "operator_id", length = 8, nullable = false)
    private String operatorId;

    @Column(name = "description", length = 50, nullable = false)
    private String description;

    @Column(name = "prev_hash", length = 16, nullable = false)
    private String prevHash;

    @Column(name = "curr_hash", length = 16, nullable = false)
    private String currHash;

    @Column(name = "chain_status", length = 1, nullable = false)
    private String chainStatus;

    /** Optional cryptographic HMAC-SHA256 chain value when pipeline.audit.hmac-enabled=true. */
    @Column(name = "hmac_hash", length = 64)
    private String hmacHash;

    public AuditRecord toRecord() {
        return new AuditRecord(
                sequenceNum, date, time, programId, actionCode, txnSequence,
                accountNum, amount, beforeBalance, afterBalance, operatorId,
                description, prevHash, currHash, chainStatus
        );
    }

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }
    public long getSequenceNum() { return sequenceNum; }
    public void setSequenceNum(long sequenceNum) { this.sequenceNum = sequenceNum; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }
    public String getProgramId() { return programId; }
    public void setProgramId(String programId) { this.programId = programId; }
    public String getActionCode() { return actionCode; }
    public void setActionCode(String actionCode) { this.actionCode = actionCode; }
    public long getTxnSequence() { return txnSequence; }
    public void setTxnSequence(long txnSequence) { this.txnSequence = txnSequence; }
    public String getAccountNum() { return accountNum; }
    public void setAccountNum(String accountNum) { this.accountNum = accountNum; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getBeforeBalance() { return beforeBalance; }
    public void setBeforeBalance(BigDecimal beforeBalance) { this.beforeBalance = beforeBalance; }
    public BigDecimal getAfterBalance() { return afterBalance; }
    public void setAfterBalance(BigDecimal afterBalance) { this.afterBalance = afterBalance; }
    public String getOperatorId() { return operatorId; }
    public void setOperatorId(String operatorId) { this.operatorId = operatorId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPrevHash() { return prevHash; }
    public void setPrevHash(String prevHash) { this.prevHash = prevHash; }
    public String getCurrHash() { return currHash; }
    public void setCurrHash(String currHash) { this.currHash = currHash; }
    public String getChainStatus() { return chainStatus; }
    public void setChainStatus(String chainStatus) { this.chainStatus = chainStatus; }
    public String getHmacHash() { return hmacHash; }
    public void setHmacHash(String hmacHash) { this.hmacHash = hmacHash; }
}
