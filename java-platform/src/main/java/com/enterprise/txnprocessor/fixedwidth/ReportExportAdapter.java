package com.enterprise.txnprocessor.fixedwidth;

import com.enterprise.txnprocessor.domain.AuditRecord;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.service.AuditService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Exports legacy-compatible report files (validation-errors.rpt, reconciliation.rpt,
 * regulatory-reports.rpt, audit-integrity.rpt) and master-audit-trail.dat for downstream consumers.
 */
@Component
public class ReportExportAdapter {

    private static final Logger log = LoggerFactory.getLogger(ReportExportAdapter.class);

    private final AuditRepository auditRepository;
    private final AuditRecordCodec auditRecordCodec;

    public ReportExportAdapter(AuditRepository auditRepository, AuditRecordCodec auditRecordCodec) {
        this.auditRepository = auditRepository;
        this.auditRecordCodec = auditRecordCodec;
    }

    public void exportReports(String batchRunId, Path outputDir, Map<String, String> reports) throws IOException {
        Files.createDirectories(outputDir);
        writeIfPresent(outputDir.resolve("validation-errors.rpt"), reports.get("TXNVAL00"));
        writeIfPresent(outputDir.resolve("reconciliation.rpt"), reports.get("RECON00"));
        writeIfPresent(outputDir.resolve("regulatory-reports.rpt"), reports.get("REGRPT00"));
        writeIfPresent(outputDir.resolve("audit-integrity.rpt"), reports.get("AUDIT00"));

        List<AuditRecord> masterAudit = auditRepository
                .findByBatchRunIdAndStageOrderBySequenceNumAsc(batchRunId, AuditService.MASTER_STAGE)
                .stream()
                .map(AuditEntity::toRecord)
                .toList();
        if (!masterAudit.isEmpty()) {
            auditRecordCodec.writeFile(outputDir.resolve("master-audit-trail.dat"), masterAudit);
        }
        log.info("Exported reports for batchRunId={} to {}", batchRunId, outputDir);
    }

    private void writeIfPresent(Path file, String content) throws IOException {
        if (content != null) {
            Files.writeString(file, content, StandardCharsets.UTF_8);
        }
    }
}
