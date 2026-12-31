package com.enterprise.txnprocessor.parity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.enterprise.txnprocessor.config.PipelineProperties;
import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.domain.AuditRecord;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.fixedwidth.AccountRecordCodec;
import com.enterprise.txnprocessor.fixedwidth.AuditRecordCodec;
import com.enterprise.txnprocessor.fixedwidth.FileImportAdapter;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.service.PipelineOrchestrator;
import com.enterprise.txnprocessor.service.StepResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Golden-file parity test: compiles and executes the real COBOL pipeline via GnuCOBOL
 * (scripts/run-pipeline.sh) in an isolated temp workspace, then runs the exact same
 * generated accounts.dat and transactions.dat through the Java Spring Boot pipeline
 * and diffs all reports, account balances, step return codes, and master audit trail.
 */
@SpringBootTest
class CobolGoldenFileParityTest {

    @Autowired private FileImportAdapter fileImportAdapter;
    @Autowired private PipelineOrchestrator orchestrator;
    @Autowired private AccountRepository accountRepository;
    @Autowired private AccountRecordCodec accountRecordCodec;
    @Autowired private AuditRecordCodec auditRecordCodec;
    @Autowired private PipelineProperties properties;

    @TempDir Path tempDir;

    @Test
    void exactParityWithGnuCobolPipeline() throws Exception {
        assumeTrue(isCobcAvailable(), "GnuCOBOL (cobc) not installed; skipping golden-file parity test");

        Path repoRoot = locateRepoRoot();
        Path cobolWorkspace = tempDir.resolve("cobol-run");
        copyDirectory(repoRoot.resolve("src"), cobolWorkspace.resolve("src"));
        copyDirectory(repoRoot.resolve("scripts"), cobolWorkspace.resolve("scripts"));

        // Create directories and generate sample data via GENDATA0.cbl
        Files.createDirectories(cobolWorkspace.resolve("bin"));
        Files.createDirectories(cobolWorkspace.resolve("data/input"));
        Files.createDirectories(cobolWorkspace.resolve("data/work"));
        Files.createDirectories(cobolWorkspace.resolve("data/output"));
        Process genCompile = new ProcessBuilder(
                "cobc", "-x", "-o", "bin/GENDATA0", "-I", ".", "src/programs/GENDATA0.cbl")
                .directory(cobolWorkspace.toFile())
                .redirectErrorStream(true)
                .start();
        String genCompileLog = new String(genCompile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(genCompile.waitFor())
                .withFailMessage("Failed to compile GENDATA0:\n%s", genCompileLog)
                .isEqualTo(0);

        Process genRun = new ProcessBuilder("./bin/GENDATA0")
                .directory(cobolWorkspace.toFile())
                .redirectErrorStream(true)
                .start();
        String genRunLog = new String(genRun.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(genRun.waitFor())
                .withFailMessage("Failed to run GENDATA0:\n%s", genRunLog)
                .isEqualTo(0);

        // Run the real COBOL pipeline (compile + 6 stages via scripts/run-pipeline.sh)
        ProcessBuilder pb = new ProcessBuilder("bash", "scripts/run-pipeline.sh");
        pb.directory(cobolWorkspace.toFile());
        pb.redirectErrorStream(true);
        Process proc = pb.start();
        String cobolLog = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int cobolExit = proc.waitFor();
        // Sample data has 7 validation rejects (RC=4) and 1 processing failure (RC=4), so overall RC=4
        assertThat(cobolExit)
                .withFailMessage("COBOL pipeline returned unexpected exit %d:\n%s", cobolExit, cobolLog)
                .isEqualTo(4);

        // Extract the run date/time stamped by COBOL in master-audit-trail.dat so Java uses the same date/time
        List<AuditRecord> cobolMasterAudit = auditRecordCodec.readFile(
                cobolWorkspace.resolve("data/output/master-audit-trail.dat"));
        assertThat(cobolMasterAudit).isNotEmpty();
        String cobolRunDate = cobolMasterAudit.get(0).date();
        String cobolRunTime = cobolMasterAudit.get(0).time();

        // 1. Run Java pipeline with exact COBOL compatibility mode (including Band-1 interest quirk)
        boolean prevQuirk = properties.isCobolBand1InterestQuirk();
        try {
            properties.setCobolBand1InterestQuirk(true);
            String batchRunId = "golden-" + UUID.randomUUID();
            fileImportAdapter.importAccounts(batchRunId, cobolWorkspace.resolve("data/input/accounts.dat"));
            fileImportAdapter.importTransactions(batchRunId, cobolWorkspace.resolve("data/input/transactions.dat"));

            Path javaOutputDir = tempDir.resolve("java-output");
            PipelineOrchestrator.PipelineExecutionResult javaResult =
                    orchestrator.runPipeline(batchRunId, cobolRunDate, cobolRunTime, javaOutputDir);

            // Verify all 6 stage return codes match COBOL exactly: 4, 4, 0, 0, 0, 0
            assertThat(javaResult.steps()).extracting(StepResult::returnCode)
                    .containsExactly(4, 4, 0, 0, 0, 0);
            assertThat(javaResult.finalReturnCode()).isEqualTo(4);

            // Verify all 29 updated account balances, daily debits/credits, and txn counts match COBOL
            List<AccountRecord> cobolUpdatedAccounts = accountRecordCodec.readFile(
                    cobolWorkspace.resolve("data/work/accounts-updated.dat"));
            List<AccountEntity> javaUpdatedAccounts =
                    accountRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);
            assertThat(javaUpdatedAccounts).hasSize(cobolUpdatedAccounts.size());

            Map<String, AccountRecord> cobolByNum = cobolUpdatedAccounts.stream()
                    .collect(Collectors.toMap(a -> a.accountNum().trim(), a -> a));
            for (AccountEntity javaAcct : javaUpdatedAccounts) {
                AccountRecord cAcct = cobolByNum.get(javaAcct.getAccountNum().trim());
                assertThat(cAcct).isNotNull();
                assertThat(javaAcct.getCurrentBalance())
                        .withFailMessage("Balance mismatch for %s: Java=%s COBOL=%s",
                                javaAcct.getAccountNum(), javaAcct.getCurrentBalance(), cAcct.currentBalance())
                        .isEqualByComparingTo(cAcct.currentBalance());
                assertThat(javaAcct.getDailyDebitTotal()).isEqualByComparingTo(cAcct.dailyDebitTotal());
                assertThat(javaAcct.getDailyCreditTotal()).isEqualByComparingTo(cAcct.dailyCreditTotal());
                assertThat(javaAcct.getDailyTxnCount()).isEqualTo(cAcct.dailyTxnCount());
            }

            // Verify Master Audit Trail hash chain parity (sequence numbers, programs, actions, txn seqs, prev/curr hashes)
            List<AuditRecord> javaMasterAudit = auditRecordCodec.readFile(
                    javaOutputDir.resolve("master-audit-trail.dat"));
            assertThat(javaMasterAudit).hasSize(cobolMasterAudit.size());
            for (int i = 0; i < cobolMasterAudit.size(); i++) {
                AuditRecord c = cobolMasterAudit.get(i);
                AuditRecord j = javaMasterAudit.get(i);
                assertThat(j.sequenceNum()).isEqualTo(c.sequenceNum());
                assertThat(j.programId()).isEqualTo(c.programId());
                assertThat(j.actionCode()).isEqualTo(c.actionCode());
                assertThat(j.txnSequence()).isEqualTo(c.txnSequence());
                assertThat(j.prevHash()).isEqualTo(c.prevHash());
                assertThat(j.currHash())
                        .withFailMessage("Audit hash mismatch at seq %d: Java=%s COBOL=%s",
                                c.sequenceNum(), j.currHash(), c.currHash())
                        .isEqualTo(c.currHash());
            }

            // Diff all 4 generated reports (normalizing only wall-clock timestamp lines)
            for (String reportName : List.of(
                    "validation-errors.rpt",
                    "reconciliation.rpt",
                    "regulatory-reports.rpt",
                    "audit-integrity.rpt")) {
                String cobolRpt = normalizeReport(Files.readString(
                        cobolWorkspace.resolve("data/output").resolve(reportName), StandardCharsets.UTF_8));
                String javaRpt = normalizeReport(Files.readString(
                        javaOutputDir.resolve(reportName), StandardCharsets.UTF_8));
                assertThat(javaRpt)
                        .withFailMessage("Report parity mismatch for %s", reportName)
                        .isEqualTo(cobolRpt);
            }
        } finally {
            properties.setCobolBand1InterestQuirk(prevQuirk);
        }
    }

    private String normalizeReport(String content) {
        return content.replace("\r\n", "\n")
                .lines()
                .map(line -> line.replaceFirst("Run Date:\\s+\\d{4}-\\d{2}-\\d{2}\\s+Run Time:\\s+\\d{2}:\\d{2}:\\d{2}",
                        "Run Date: YYYY-MM-DD  Run Time: HH:MM:SS"))
                .map(line -> line.replaceFirst("Generated:\\s+\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}",
                        "Generated: YYYY-MM-DD HH:MM:SS"))
                .map(line -> line.replaceAll("\\s+$", ""))
                .collect(Collectors.joining("\n"));
    }

    private boolean isCobcAvailable() {
        try {
            Process p = new ProcessBuilder("cobc", "--version").start();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private Path locateRepoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("src/programs/TXNVAL00.cbl"))) {
            return cwd;
        }
        if (Files.exists(cwd.getParent().resolve("src/programs/TXNVAL00.cbl"))) {
            return cwd.getParent();
        }
        throw new IllegalStateException("Could not locate COBOL repository root from " + cwd);
    }

    private void copyDirectory(Path source, Path target) throws IOException {
        try (var stream = Files.walk(source)) {
            for (Path src : stream.toList()) {
                Path dest = target.resolve(source.relativize(src));
                if (Files.isDirectory(src)) {
                    Files.createDirectories(dest);
                } else {
                    Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
