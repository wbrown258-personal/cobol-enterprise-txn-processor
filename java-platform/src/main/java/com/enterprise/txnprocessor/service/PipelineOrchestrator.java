package com.enterprise.txnprocessor.service;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.entity.BatchRunEntity;
import com.enterprise.txnprocessor.fixedwidth.ReportExportAdapter;
import com.enterprise.txnprocessor.repository.BatchRunRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Orchestrates the 6-stage financial batch pipeline with JCL COND=(8,LT) semantics:
 *   TXNVAL00 -> TXNPRC00 -> LEDGR00 -> RECON00 -> REGRPT00 -> AUDIT00
 *
 * Unlike scripts/run-pipeline.sh (which runs all steps unconditionally), this orchestrator
 * deliberately enforces jcl/DAILY.jcl COND=(8,LT) gating: if any step returns RC >= 8,
 * all remaining steps are skipped and the batch run terminates with that return code.
 */
@Service
public class PipelineOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(PipelineOrchestrator.class);
    public static final int JCL_ABORT_THRESHOLD = 8;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HHmmss");

    private final ValidationService validationService;
    private final ProcessingService processingService;
    private final LedgerService ledgerService;
    private final ReconciliationService reconciliationService;
    private final RegulatoryReportService regulatoryReportService;
    private final AuditService auditService;
    private final BatchRunRepository batchRunRepository;
    private final ReportExportAdapter reportExportAdapter;
    private final PipelineProperties properties;
    private final ObjectMapper objectMapper;

    public PipelineOrchestrator(
            ValidationService validationService,
            ProcessingService processingService,
            LedgerService ledgerService,
            ReconciliationService reconciliationService,
            RegulatoryReportService regulatoryReportService,
            AuditService auditService,
            BatchRunRepository batchRunRepository,
            ReportExportAdapter reportExportAdapter,
            PipelineProperties properties,
            ObjectMapper objectMapper
    ) {
        this.validationService = validationService;
        this.processingService = processingService;
        this.ledgerService = ledgerService;
        this.reconciliationService = reconciliationService;
        this.regulatoryReportService = regulatoryReportService;
        this.auditService = auditService;
        this.batchRunRepository = batchRunRepository;
        this.reportExportAdapter = reportExportAdapter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public PipelineExecutionResult runPipeline(String batchRunId) {
        LocalDateTime now = LocalDateTime.now();
        return runPipeline(batchRunId, now.format(DATE_FMT), now.format(TIME_FMT), null);
    }

    public PipelineExecutionResult runPipeline(String batchRunId, String runDate, String runTime, Path exportDirOverride) {
        MDC.put("batchRunId", batchRunId);
        try {
            if (properties.getAudit().isHmacEnabled()
                    && (properties.getAudit().getHmacSecret() == null
                    || properties.getAudit().getHmacSecret().isBlank())) {
                throw new IllegalStateException(
                        "pipeline.audit.hmac-secret must be configured when pipeline.audit.hmac-enabled is true");
            }
            BatchRunEntity run = claimBatchRun(batchRunId, runDate, runTime);

            List<StepResult> executedSteps = new ArrayList<>();
            Map<String, String> reports = new LinkedHashMap<>();
            int maxRc = 0;
            String abortedAt = null;

            List<StageRunner> stages = List.of(
                    new StageRunner("TXNVAL00", () -> validationService.execute(batchRunId, runDate, runTime)),
                    new StageRunner("TXNPRC00", () -> processingService.execute(batchRunId, runDate, runTime)),
                    new StageRunner("LEDGR00", () -> ledgerService.execute(batchRunId, runDate, runTime)),
                    new StageRunner("RECON00", () -> reconciliationService.execute(batchRunId, runDate, runTime)),
                    new StageRunner("REGRPT00", () -> regulatoryReportService.execute(batchRunId, runDate, runTime)),
                    new StageRunner("AUDIT00", () -> auditService.execute(batchRunId, runDate, runTime))
            );

            for (StageRunner stage : stages) {
                StepResult result;
                try {
                    result = stage.action().run();
                } catch (RuntimeException ex) {
                    run.setStatus("FAILED");
                    run.setAbortedAtStep(stage.programId());
                    run.setFinalRc(maxRc);
                    run.setStepResultsJson(serializeStepSummaries(executedSteps));
                    run.setCompletedAt(Instant.now());
                    batchRunRepository.save(run);
                    log.error("Stage {} threw exception; batch marked FAILED", stage.programId(), ex);
                    throw ex;
                }
                executedSteps.add(result);
                if (result.reportContent() != null) {
                    reports.put(stage.programId(), result.reportContent());
                }
                if (result.returnCode() > maxRc) {
                    maxRc = result.returnCode();
                }

                // JCL COND=(8,LT): abort remaining steps when RC >= 8
                if (result.returnCode() >= JCL_ABORT_THRESHOLD) {
                    abortedAt = stage.programId();
                    log.warn("JCL COND gating triggered: {} returned RC={} (>= 8); skipping remaining steps",
                            stage.programId(), result.returnCode());
                    break;
                }
            }

            if (properties.isExportFiles() || exportDirOverride != null) {
                Path outDir = exportDirOverride != null
                        ? exportDirOverride
                        : Path.of(properties.getOutputDir());
                try {
                    reportExportAdapter.exportReports(batchRunId, outDir, reports);
                } catch (IOException e) {
                    log.error("Failed to export report files for batchRunId={}", batchRunId, e);
                }
            }

            String finalStatus = abortedAt != null ? "ABORTED"
                    : (maxRc == 0 ? "SUCCESS" : "WARNING");
            run.setStatus(finalStatus);
            run.setFinalRc(maxRc);
            run.setAbortedAtStep(abortedAt);
            run.setStepResultsJson(serializeStepSummaries(executedSteps));
            run.setReportsJson(serializeReports(reports));
            run.setCompletedAt(Instant.now());
            batchRunRepository.save(run);

            log.info("Pipeline finished: status={}, finalRc={}, stepsExecuted={}, abortedAt={}",
                    finalStatus, maxRc, executedSteps.size(), abortedAt);

            return new PipelineExecutionResult(
                    batchRunId, runDate, runTime, finalStatus, maxRc, abortedAt, executedSteps, reports
            );
        } finally {
            MDC.remove("batchRunId");
        }
    }

    private BatchRunEntity claimBatchRun(String batchRunId, String runDate, String runTime) {
        if (batchRunRepository.existsById(batchRunId)) {
            int updated = batchRunRepository.claimForExecution(batchRunId, runDate, runTime);
            if (updated == 0) {
                throw new IllegalStateException(
                        "Batch run " + batchRunId + " has already been started or completed");
            }
            return batchRunRepository.findById(batchRunId).orElseThrow();
        }
        BatchRunEntity created = new BatchRunEntity();
        created.setBatchRunId(batchRunId);
        created.setRunDate(runDate);
        created.setRunTime(runTime);
        created.setStatus("RUNNING");
        created.setAbortedAtStep(null);
        created.setCreatedAt(Instant.now());
        try {
            batchRunRepository.saveAndFlush(created);
            return created;
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException(
                    "Batch run " + batchRunId + " was concurrently started by another request", ex);
        }
    }

    private String serializeStepSummaries(List<StepResult> steps) {
        List<Map<String, Object>> summaries = steps.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("programId", s.programId());
            m.put("stepName", s.stepName());
            m.put("returnCode", s.returnCode());
            m.put("metrics", s.metrics());
            return m;
        }).toList();
        try {
            return objectMapper.writeValueAsString(summaries);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    private String serializeReports(Map<String, String> reports) {
        try {
            return objectMapper.writeValueAsString(reports);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    @FunctionalInterface
    private interface StageAction {
        StepResult run();
    }

    private record StageRunner(String programId, StageAction action) {}

    public record PipelineExecutionResult(
            String batchRunId,
            String runDate,
            String runTime,
            String status,
            int finalReturnCode,
            String abortedAtStep,
            List<StepResult> steps,
            Map<String, String> reports
    ) {}
}
