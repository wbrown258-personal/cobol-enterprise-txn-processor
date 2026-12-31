package com.enterprise.txnprocessor.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "exceptions", indexes = {
    @Index(name = "idx_exceptions_run", columnList = "batch_run_id")
})
public class ExceptionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_run_id", length = 64, nullable = false)
    private String batchRunId;

    @Column(name = "account_num", length = 12, nullable = false)
    private String accountNum;

    @Column(name = "exception_type", length = 3, nullable = false)
    private String exceptionType;

    @Column(name = "severity", length = 1, nullable = false)
    private String severity;

    @Column(name = "description", length = 80, nullable = false)
    private String description;

    @Column(name = "observed_value", precision = 15, scale = 2, nullable = false)
    private BigDecimal observedValue;

    @Column(name = "threshold_value", precision = 15, scale = 2, nullable = false)
    private BigDecimal thresholdValue;

    public Long getId() { return id; }
    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public String getAccountNum() { return accountNum; }
    public void setAccountNum(String accountNum) { this.accountNum = accountNum; }
    public String getExceptionType() { return exceptionType; }
    public void setExceptionType(String exceptionType) { this.exceptionType = exceptionType; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getObservedValue() { return observedValue; }
    public void setObservedValue(BigDecimal observedValue) { this.observedValue = observedValue; }
    public BigDecimal getThresholdValue() { return thresholdValue; }
    public void setThresholdValue(BigDecimal thresholdValue) { this.thresholdValue = thresholdValue; }
}
