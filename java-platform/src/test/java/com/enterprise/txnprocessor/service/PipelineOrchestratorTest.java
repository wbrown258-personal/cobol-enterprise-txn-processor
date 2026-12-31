package com.enterprise.txnprocessor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.fixedwidth.ReportExportAdapter;
import com.enterprise.txnprocessor.repository.BatchRunRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PipelineOrchestratorTest {

    @Test
    void jclCondGatingAbortsRemainingStepsWhenRcIsAtLeast8() {
        ValidationService val = mock(ValidationService.class);
        ProcessingService prc = mock(ProcessingService.class);
        LedgerService ldg = mock(LedgerService.class);
        ReconciliationService rec = mock(ReconciliationService.class);
        RegulatoryReportService rpt = mock(RegulatoryReportService.class);
        AuditService aud = mock(AuditService.class);
        BatchRunRepository runRepo = mock(BatchRunRepository.class);
        ReportExportAdapter exportAdapter = mock(ReportExportAdapter.class);
        PipelineProperties props = new PipelineProperties();
        props.setExportFiles(false);

        when(runRepo.findById(anyString())).thenReturn(Optional.empty());
        when(val.execute(anyString(), anyString(), anyString()))
                .thenReturn(new StepResult("TXNVAL00", "Val", 4, Map.of())); // RC=4 continues
        when(prc.execute(anyString(), anyString(), anyString()))
                .thenReturn(new StepResult("TXNPRC00", "Prc", 4, Map.of())); // RC=4 continues
        when(ldg.execute(anyString(), anyString(), anyString()))
                .thenReturn(new StepResult("LEDGR00", "Ldg", 0, Map.of()));
        when(rec.execute(anyString(), anyString(), anyString()))
                .thenReturn(new StepResult("RECON00", "Rec", 8, Map.of())); // RC=8 -> ABORT!

        PipelineOrchestrator orchestrator = new PipelineOrchestrator(
                val, prc, ldg, rec, rpt, aud, runRepo, exportAdapter, props, new ObjectMapper());

        PipelineOrchestrator.PipelineExecutionResult res =
                orchestrator.runPipeline("run-1", "20260331", "120000", null);

        assertThat(res.status()).isEqualTo("ABORTED");
        assertThat(res.finalReturnCode()).isEqualTo(8);
        assertThat(res.abortedAtStep()).isEqualTo("RECON00");
        assertThat(res.steps()).hasSize(4);
        verify(rpt, never()).execute(anyString(), anyString(), anyString());
        verify(aud, never()).execute(anyString(), anyString(), anyString());
    }

    @Test
    void marksBatchFailedWhenStageThrows() {
        ValidationService val = mock(ValidationService.class);
        ProcessingService prc = mock(ProcessingService.class);
        LedgerService ldg = mock(LedgerService.class);
        ReconciliationService rec = mock(ReconciliationService.class);
        RegulatoryReportService rpt = mock(RegulatoryReportService.class);
        AuditService aud = mock(AuditService.class);
        BatchRunRepository runRepo = mock(BatchRunRepository.class);
        ReportExportAdapter exportAdapter = mock(ReportExportAdapter.class);
        PipelineProperties props = new PipelineProperties();
        props.setExportFiles(false);

        when(runRepo.findById(anyString())).thenReturn(Optional.empty());
        when(val.execute(anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("db failure"));

        PipelineOrchestrator orchestrator = new PipelineOrchestrator(
                val, prc, ldg, rec, rpt, aud, runRepo, exportAdapter, props, new ObjectMapper());

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                orchestrator.runPipeline("run-fail", "20260331", "120000", null))
                .isInstanceOf(RuntimeException.class);

        verify(runRepo, atLeastOnce()).save(argThat(run ->
                "FAILED".equals(run.getStatus()) && "TXNVAL00".equals(run.getAbortedAtStep())));
    }
}
