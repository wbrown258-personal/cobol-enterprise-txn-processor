package com.enterprise.txnprocessor.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "batch_runs")
public class BatchRunEntity {

    @Id
    @Column(name = "batch_run_id", length = 64)
    private String batchRunId;

    @Column(name = "run_date", length = 8, nullable = false)
    private String runDate;

    @Column(name = "run_time", length = 6, nullable = false)
    private String runTime;

    @Column(name = "status", length = 20, nullable = false)
    private String status;

    @Column(name = "final_rc")
    private int finalRc;

    @Column(name = "aborted_at_step", length = 32)
    private String abortedAtStep;

    @Column(name = "step_results_json", columnDefinition = "TEXT")
    private String stepResultsJson;

    @Column(name = "reports_json", columnDefinition = "TEXT")
    private String reportsJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public String getBatchRunId() { return batchRunId; }
    public void setBatchRunId(String batchRunId) { this.batchRunId = batchRunId; }
    public String getRunDate() { return runDate; }
    public void setRunDate(String runDate) { this.runDate = runDate; }
    public String getRunTime() { return runTime; }
    public void setRunTime(String runTime) { this.runTime = runTime; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getFinalRc() { return finalRc; }
    public void setFinalRc(int finalRc) { this.finalRc = finalRc; }
    public String getAbortedAtStep() { return abortedAtStep; }
    public void setAbortedAtStep(String abortedAtStep) { this.abortedAtStep = abortedAtStep; }
    public String getStepResultsJson() { return stepResultsJson; }
    public void setStepResultsJson(String stepResultsJson) { this.stepResultsJson = stepResultsJson; }
    public String getReportsJson() { return reportsJson; }
    public void setReportsJson(String reportsJson) { this.reportsJson = reportsJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
