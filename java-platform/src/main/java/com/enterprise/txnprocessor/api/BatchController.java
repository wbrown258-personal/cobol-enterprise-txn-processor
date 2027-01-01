package com.enterprise.txnprocessor.api;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.padRight;
import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.truncate;

import com.enterprise.txnprocessor.api.dto.BatchDtos.*;
import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.domain.TransactionRecord;
import com.enterprise.txnprocessor.entity.*;
import com.enterprise.txnprocessor.fixedwidth.FileImportAdapter;
import com.enterprise.txnprocessor.repository.*;
import com.enterprise.txnprocessor.service.AuditService;
import com.enterprise.txnprocessor.service.PipelineOrchestrator;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Validated
@RequestMapping("/api/v1/batches")
public class BatchController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HHmmss");

    private final BatchRunRepository batchRunRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final ErrorRepository errorRepository;
    private final ExceptionRepository exceptionRepository;
    private final AuditRepository auditRepository;
    private final FileImportAdapter fileImportAdapter;
    private final PipelineOrchestrator orchestrator;
    private final PipelineProperties properties;
    private final ObjectMapper objectMapper;

    public BatchController(
            BatchRunRepository batchRunRepository,
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            JournalEntryRepository journalEntryRepository,
            ErrorRepository errorRepository,
            ExceptionRepository exceptionRepository,
            AuditRepository auditRepository,
            FileImportAdapter fileImportAdapter,
            PipelineOrchestrator orchestrator,
            PipelineProperties properties,
            ObjectMapper objectMapper
    ) {
        this.batchRunRepository = batchRunRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.errorRepository = errorRepository;
        this.exceptionRepository = exceptionRepository;
        this.auditRepository = auditRepository;
        this.fileImportAdapter = fileImportAdapter;
        this.orchestrator = orchestrator;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public ResponseEntity<CreateBatchResponse> createBatch() {
        String id = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        BatchRunEntity entity = new BatchRunEntity();
        entity.setBatchRunId(id);
        entity.setRunDate(now.format(DATE_FMT));
        entity.setRunTime(now.format(TIME_FMT));
        entity.setStatus("CREATED");
        entity.setCreatedAt(Instant.now());
        batchRunRepository.save(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreateBatchResponse(id, "CREATED"));
    }

    @GetMapping
    public List<BatchRunEntity> listBatches() {
        return batchRunRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/{batchRunId}")
    public BatchRunEntity getBatch(@PathVariable String batchRunId) {
        return batchRunRepository.findById(batchRunId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch run not found"));
    }

    @PostMapping("/{batchRunId}/accounts")
    @Transactional(rollbackFor = Exception.class)
    public ResponseEntity<Map<String, Object>> submitAccounts(
            @PathVariable String batchRunId,
            @Valid @RequestBody List<AccountSubmission> submissions
    ) {
        ensureBatchExists(batchRunId);
        int order = (int) accountRepository.countByBatchRunId(batchRunId);
        for (AccountSubmission s : submissions) {
            order++;
            AccountRecord rec = new AccountRecord(
                    padRight(s.accountNum(), 12),
                    padRight(s.accountName(), 30),
                    padRight(s.accountType(), 3),
                    padRight(s.tier(), 1),
                    padRight(s.status(), 1),
                    padRight(s.currency(), 3),
                    truncate(s.openingBalance(), 2),
                    truncate(s.openingBalance(), 2),
                    BigDecimal.ZERO.setScale(2),
                    BigDecimal.ZERO.setScale(2),
                    0,
                    BigDecimal.ZERO.setScale(2),
                    truncate(s.dailyXfrLimit() != null ? s.dailyXfrLimit() : BigDecimal.ZERO, 2),
                    truncate(s.overdraftLimit() != null ? s.overdraftLimit() : BigDecimal.ZERO, 2),
                    truncate(s.riskWeight() != null ? s.riskWeight() : BigDecimal.ONE, 2),
                    padRight(s.sectorCode() != null ? s.sectorCode() : "FINA", 4),
                    padRight(s.openDate() != null ? s.openDate() : "20200101", 8),
                    padRight(s.openDate() != null ? s.openDate() : "20200101", 8),
                    padRight(s.branchCode() != null ? s.branchCode() : "BR001", 6)
            );
            accountRepository.save(AccountEntity.fromRecord(batchRunId, order, rec));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("batchRunId", batchRunId, "accountsAdded", submissions.size()));
    }

    @PostMapping("/{batchRunId}/transactions")
    @Transactional(rollbackFor = Exception.class)
    public ResponseEntity<Map<String, Object>> submitTransactions(
            @PathVariable String batchRunId,
            @Valid @RequestBody List<TransactionSubmission> submissions
    ) {
        ensureBatchExists(batchRunId);
        int order = (int) transactionRepository.countByBatchRunId(batchRunId);
        for (TransactionSubmission s : submissions) {
            order++;
            TransactionRecord rec = new TransactionRecord(
                    s.sequenceNum(),
                    padRight(s.date(), 8),
                    padRight(s.time(), 6),
                    padRight(s.type(), 3),
                    padRight(s.sourceAccount(), 12),
                    padRight(s.targetAccount() != null ? s.targetAccount() : "", 12),
                    truncate(s.amount(), 2),
                    padRight(s.currency(), 3),
                    padRight(s.description() != null ? s.description() : "", 40),
                    padRight(s.operatorId() != null ? s.operatorId() : "API", 8),
                    padRight(s.branchCode() != null ? s.branchCode() : "BR001", 6),
                    padRight(s.reasonCode() != null ? s.reasonCode() : "", 4),
                    "P",
                    "   ",
                    s.batchId(),
                    " ".repeat(16)
            );
            transactionRepository.save(TransactionEntity.fromRecord(batchRunId, order, rec));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("batchRunId", batchRunId, "transactionsAdded", submissions.size()));
    }

    @PostMapping("/{batchRunId}/import")
    public ImportFilesResponse importLegacyFiles(
            @PathVariable String batchRunId,
            @RequestBody(required = false) ImportFilesRequest request
    ) throws IOException {
        ensureBatchExists(batchRunId);
        Path configuredInputDir = Path.of(properties.getInputDir()).normalize();
        Path baseDir = configuredInputDir.toAbsolutePath().normalize();
        Path acctPath = resolveWithinInputDir(configuredInputDir, baseDir,
                request != null ? request.accountsFile() : null, "accounts.dat");
        Path txnPath = resolveWithinInputDir(configuredInputDir, baseDir,
                request != null ? request.transactionsFile() : null, "transactions.dat");
        FileImportAdapter.ImportCounts counts = fileImportAdapter.importBatchFiles(batchRunId, acctPath, txnPath);
        return new ImportFilesResponse(batchRunId, counts.accountsImported(), counts.transactionsImported());
    }

    private Path resolveWithinInputDir(
            Path configuredInputDir, Path baseDir, String requestedPath, String defaultFilename) {
        if (requestedPath == null || requestedPath.isBlank()) {
            return baseDir.resolve(defaultFilename).toAbsolutePath().normalize();
        }
        Path req = Path.of(requestedPath);
        Path candidate;
        if (req.isAbsolute()) {
            candidate = req;
        } else if (!configuredInputDir.isAbsolute()
                && !configuredInputDir.toString().isEmpty()
                && req.normalize().startsWith(configuredInputDir)) {
            candidate = req;
        } else {
            candidate = baseDir.resolve(req);
        }
        Path normalized = candidate.toAbsolutePath().normalize();
        if (!normalized.startsWith(baseDir)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Import file path must stay within configured input directory");
        }
        return normalized;
    }

    @PostMapping("/{batchRunId}/run")
    public PipelineOrchestrator.PipelineExecutionResult runBatch(@PathVariable String batchRunId) {
        ensureBatchExists(batchRunId);
        try {
            return orchestrator.runPipeline(batchRunId);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        }
    }

    @GetMapping("/{batchRunId}/accounts")
    public List<AccountEntity> getAccounts(@PathVariable String batchRunId) {
        ensureBatchExists(batchRunId);
        return accountRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);
    }

    @GetMapping("/{batchRunId}/transactions")
    public List<TransactionEntity> getTransactions(
            @PathVariable String batchRunId,
            @RequestParam(required = false) String status
    ) {
        ensureBatchExists(batchRunId);
        if (status != null && !status.isBlank()) {
            return transactionRepository.findByBatchRunIdAndStatusOrderByLineOrderAsc(batchRunId, status);
        }
        return transactionRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);
    }

    @GetMapping("/{batchRunId}/journal")
    public List<JournalEntryEntity> getJournalEntries(@PathVariable String batchRunId) {
        ensureBatchExists(batchRunId);
        return journalEntryRepository.findByBatchRunIdOrderByEntryNumAsc(batchRunId);
    }

    @GetMapping("/{batchRunId}/reports")
    public Map<String, String> getReports(@PathVariable String batchRunId) {
        BatchRunEntity run = batchRunRepository.findById(batchRunId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch run not found"));
        if (run.getReportsJson() == null || run.getReportsJson().isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(run.getReportsJson(), new TypeReference<>() {});
        } catch (IOException e) {
            return Map.of();
        }
    }

    @GetMapping("/{batchRunId}/errors")
    public List<ErrorEntity> getErrors(@PathVariable String batchRunId) {
        ensureBatchExists(batchRunId);
        return errorRepository.findByBatchRunIdOrderByIdAsc(batchRunId);
    }

    @GetMapping("/{batchRunId}/exceptions")
    public List<ExceptionEntity> getExceptions(@PathVariable String batchRunId) {
        ensureBatchExists(batchRunId);
        return exceptionRepository.findByBatchRunIdOrderByIdAsc(batchRunId);
    }

    @GetMapping("/{batchRunId}/audit")
    public List<AuditEntity> getAuditTrail(
            @PathVariable String batchRunId,
            @RequestParam(defaultValue = AuditService.MASTER_STAGE) String stage
    ) {
        ensureBatchExists(batchRunId);
        return auditRepository.findByBatchRunIdAndStageOrderBySequenceNumAsc(batchRunId, stage);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, String>> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    private void ensureBatchExists(String batchRunId) {
        if (!batchRunRepository.existsById(batchRunId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch run not found: " + batchRunId);
        }
    }
}
