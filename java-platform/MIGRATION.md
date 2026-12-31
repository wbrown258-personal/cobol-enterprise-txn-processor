# COBOL-to-Java Platform Migration Notes

This document records every business rule preserved from the legacy COBOL batch pipeline (`src/programs/*.cbl` and `src/copybooks/*.cpy`), every deliberate design decision for known legacy discrepancies, and how to build, run, and verify the new Java 17 / Spring Boot 3 platform in `java-platform/`.

---

## 1. Architecture Mapping

| Legacy COBOL Artifact | Java Platform Equivalent | Responsibility |
|---|---|---|
| `src/copybooks/TXNREC.cpy` | `domain.TransactionRecord` + `fixedwidth.TransactionRecordCodec` | 200-byte transaction record |
| `src/copybooks/ACTREC.cpy` | `domain.AccountRecord` + `fixedwidth.AccountRecordCodec` | 200-byte account master record (with GnuCOBOL + EBCDIC signed overpunch support) |
| `src/copybooks/JRNREC.cpy` | `domain.JournalEntry` + `fixedwidth.JournalEntryCodec` | 150-byte double-entry journal record |
| `src/copybooks/ERRREC.cpy` | `domain.ErrorRecord` + `fixedwidth.ErrorRecordCodec` | 180-byte error record (`E01`–`E08`) |
| `src/copybooks/AUDREC.cpy` | `domain.AuditRecord` + `fixedwidth.AuditRecordCodec` | 250-byte audit trail record |
| `src/programs/TXNVAL00.cbl` | `service.ValidationService` | Stage 1: Input validation, duplicate detection, error report |
| `src/programs/TXNPRC00.cbl` | `service.ProcessingService` | Stage 2: Transaction execution, fees, interest, journals |
| `src/programs/LEDGR00.cbl` | `service.LedgerService` | Stage 3: Double-entry general ledger posting |
| `src/programs/RECON00.cbl` | `service.ReconciliationService` | Stage 4: Account balance reconciliation & anomaly detection |
| `src/programs/REGRPT00.cbl` | `service.RegulatoryReportService` | Stage 5: Regulatory transaction summary & Basel III CAR |
| `src/programs/AUDIT00.cbl` | `service.AuditService` + `service.AuditHashService` | Stage 6: Audit consolidation & hash-chain integrity verification |
| `jcl/DAILY.jcl` | `service.PipelineOrchestrator` | JCL `COND=(8,LT)` step-gating orchestrator |
| Flat files (`data/input`, `data/work`, `data/output`) | JPA entities (`batch_runs`, `accounts`, `transactions`, `journal_entries`, `ledger_accounts`, `error_records`, `reconciliation_exceptions`, `audit_records`) + `FileImportAdapter` + `ReportExportAdapter` | Relational persistence with legacy file import/export compatibility |

---

## 2. Preserved Business Rules (Verified 1:1 Against GnuCOBOL)

All monetary arithmetic uses `java.math.BigDecimal` with `RoundingMode.DOWN` (truncation) to replicate COBOL `COMPUTE` without `ROUNDED`.

### Stage 1: Validation (`TXNVAL00` -> `ValidationService`)
- **Valid transaction types**: `DEP`, `WDR`, `XFR`, `FEE`, `INT`, `ADJ`; any other value -> `E07`.
- **Amount bounds**: `amount == 0` -> `E08`; `amount > 99,999,999,999.99` -> `E08`.
- **Date validation**: `YYYY` in `[2020, 2030]`, `MM` in `[01, 12]`, `DD` in `[01, 31]` -> else `E08`.
- **Account existence**: Source account (and target account for `XFR`) must exist -> else `E01`.
- **Account status**: Frozen (`F`) or Closed (`C`) -> `E03`.
- **Currency**: Must be in `{USD, EUR, GBP, JPY, CHF, CAD}` -> else `E05`.
- **Duplicate detection**: Previously in-memory sequence table (`WS-SEEN-SEQ-TABLE`) is now backed by the database (`TransactionRepository.existsByBatchRunIdAndSequenceNumAndStatusIn`) for horizontal safety. Duplicate sequence number -> `E06`.
- **Adjustment reason**: `ADJ` with blank reason code -> `E08`.
- **Output & return code**: Rejected transactions are marked `R` and excluded from downstream processing. Returns `RC=4` if any rejects, `RC=0` otherwise.

### Stage 2: Processing (`TXNPRC00` -> `ProcessingService`)
- **Internal accounts**: `SUSPENSE0001`, `FEREVENUE001`, `INTEXPENS001`.
- **Deposit (`DEP`)**: Credits customer balance and `dailyCreditTotal`; journals `DR SUSPENSE0001 / CR customer`.
- **Withdrawal (`WDR`)**: Checks `amount > currentBalance + overdraftLimit` -> `E02`, status `R`, not journaled. Otherwise debits customer balance and `dailyDebitTotal`; journals `DR customer / CR SUSPENSE0001`.
- **Transfer (`XFR`)**:
  - Daily transfer limit check (`dailyXfrTotal + amount > dailyXfrLimit` -> `E04`) is **skipped when `dailyXfrLimit == 0`**.
  - Funds check (`amount > currentBalance + overdraftLimit` -> `E02`).
  - Debits source (updating `dailyDebitTotal`, `dailyXfrTotal`, `dailyTxnCount`), credits target (updating `dailyCreditTotal`, `dailyTxnCount`); journals `DR source / CR target`.
- **Fee (`FEE`)**: Tier schedule `S = 0.0015`, `P = 0.0008`, `I = 0.0003`, unknown tier defaults to `S`. Truncated to 2 decimals (`RoundingMode.DOWN`). Debits customer; journals `DR customer / CR FEREVENUE001`.
- **Interest (`INT`)**: Flat daily rate (`annualRate / 365`, truncated to 8 decimal places) applied to whole balance when `balance > 0`:
  - `<= 10,000.00`: `1.50%`
  - `<= 100,000.00`: `2.25%`
  - `> 100,000.00`: `3.10%`
  - Credits customer; journals `DR INTEXPENS001 / CR customer`.
- **Adjustment (`ADJ`)**: Credits customer balance and increments `dailyTxnCount` (does **not** increment `dailyCreditTotal`, matching `TXNPRC00.cbl`); journals `DR SUSPENSE0001 / CR customer`.
- **Failed transactions**: Receive status `R`, are not written to processed transactions, and trigger `RC=4`.

### Stage 3: Ledger (`LEDGR00` -> `LedgerService`)
- Loads all accounts into `ledger_accounts` and posts every journal entry (`debit_total`, `credit_total`, `net_balance`, `posting_count`).
- Verifies total debits equal total credits; logs a warning on imbalance but **always returns `RC=0`**.

### Stage 4: Reconciliation (`RECON00` -> `ReconciliationService`)
- Verifies double-entry balance (`totalDebits == totalCredits`); failure sets `RC=8`.
- Per-account check: `expected = openingBalance + dailyCreditTotal - dailyDebitTotal`; within `$1.00` tolerance (`abs(current - expected) <= 1.00`) is balanced, otherwise `WARN`.
- Anomaly checks:
  - `dailyTxnCount > 50` -> `VOL` (`WARN`)
  - `|current - opening| / |opening| * 100 > 200%` (when `opening != 0`) -> `SWG` (`CRIT`)
  - `accountType == SUS` and `currentBalance != 0` -> `SUS` (`WARN`)
- Returns `RC=8` on failure, `RC=0` otherwise.

### Stage 5: Regulatory Reporting (`REGRPT00` -> `RegulatoryReportService`)
- Large transactions: `amount >= 10,000.00`, capped at 500 entries.
- Basel III CAR: `tier1Capital = totalAssets * 0.10` (hardcoded 10%), `RWA = sum(max(0, balance) * riskWeight)`, `CAR = tier1Capital / RWA`, compliant if `CAR >= 0.08` (8%).
- Always returns `RC=0`.

### Stage 6: Audit Consolidation (`AUDIT00` -> `AuditService`)
- Merges the 5 per-stage audit trails (`TXNVAL00`, `TXNPRC00`, `LEDGR00`, `RECON00`, `REGRPT00`) into `MASTER`.
- Missing/empty source stage trails log a warning and continue.
- Rebuilds legacy hash chain: `MOD(seq * 2654435761 + txnSeq * 40503, 9999999999)` (10 zero-padded digits) + first 6 characters of `prevHash`.
- Verifies the rebuilt chain; returns `RC=12` on any chain break, `RC=0` otherwise.

---

## 3. Deliberate Decisions on Known Legacy Discrepancies

| Discrepancy in Legacy COBOL | Deliberate Java Decision | Configuration / Reference |
|---|---|---|
| **`run-pipeline.sh` ignores JCL `COND=(8,LT)` gating** (runs all steps unconditionally and returns max RC) | **Enforced JCL semantics**: `PipelineOrchestrator` aborts remaining steps immediately whenever any stage returns `RC >= 8` (e.g., `RECON00` returning `RC=8` skips `REGRPT00` and `AUDIT00`). `RC=4` warnings (from `TXNVAL00`/`TXNPRC00`) allow subsequent steps to continue. | `PipelineOrchestrator.JCL_ABORT_THRESHOLD = 8` |
| **`general-ledger.dat` is a dead end** (written by `LEDGR00` in ACTREC layout, never read by `RECON00`) | **Kept for parity**: `LedgerService` persists all posted ledger balances to the `ledger_accounts` table for auditability and future consumers, while `ReconciliationService` continues to reconcile directly from `journal_entries` + `accounts` to preserve exact COBOL behavior. | `LedgerAccountEntity` / `LedgerService` |
| **`TXN-CHECKSUM` unused; `ERR-REPROCESS-FLAG` has no reprocess path** | **Explicitly preserved in codecs/schema and documented as unimplemented**: `TransactionRecord.checksum` and `ErrorRecord.reprocessFlag` are parsed/written for fixed-width layout compatibility and persisted in JPA, with no checksum validation or automated reprocess job added silently. | `TransactionRecord`, `ErrorRecord` |
| **Audit "hash chain" is a trivially forgeable non-cryptographic checksum** (`MOD(seq*2654435761 + txnSeq*40503, 9999999999)`) | **Preserved for parity, flagged as non-cryptographic, and augmented with optional HMAC-SHA256**: `AuditHashService` preserves the exact legacy formula by default, and supports a cryptographic HMAC-SHA256 chain covering `(seq, programId, actionCode, txnSeq, accountNum, amount, prevHmac)` behind a feature flag. | `pipeline.audit.hmac-enabled=true`, `pipeline.audit.hmac-secret` |
| **Basel III CAR uses fabricated Tier 1 capital** (hardcoded 10% of total assets) | **Preserved and explicitly labeled demo-grade**: `RegulatoryReportService` retains `Tier 1 = 10% of total assets` for parity and marks the report and Javadoc as demo-grade (not suitable for real regulatory filings). | `RegulatoryReportService` |
| **Fee/Interest transactions overwrite `TXN-AMOUNT`** (downstream reports show computed amounts, not originals) | **Both preserved**: `TransactionEntity` stores `originalAmount` (immutable input amount) alongside `amount` (updated to the computed fee/interest amount during `ProcessingService`), so downstream reports match COBOL while the original input amount is never lost. | `TransactionEntity.originalAmount` vs `amount` |
| **Dormant (`D`) accounts are not rejected; currency is not matched against the account's currency** | **Preserved and documented as known gaps**: `ValidationService` rejects only `F` (Frozen) and `C` (Closed) accounts and validates transaction currency only against the 6-currency code list, matching `TXNVAL00.cbl` exactly. | `ValidationService` |
| **COBOL `TXNPRC00.cbl` Band-1 interest control-flow quirk** (lines 486–504: in `TXNPRC00.cbl`, the `ELSE` branch of `IF ACT-CURRENT-BALANCE > 0` is paired with `IF ACT-CURRENT-BALANCE <= WS-INT-BAND1-LIMIT`, causing Band-1 balances `<= 10,000` to skip computing `WS-CALC-INTEREST` unless the quirk is active) | **Configurable via feature flag**: `pipeline.cobol-band1-interest-quirk` defaults to `false` (clean flat-rate Band-1 interest calculation) and can be set to `true` for 100% byte-for-byte parity with the legacy COBOL binary (verified by `CobolGoldenFileParityTest`). | `pipeline.cobol-band1-interest-quirk` |

---

## 4. Build, Run & Verification

### Run Unit + GnuCOBOL Golden-File Parity Tests
```bash
cd java-platform
mvn test
```
`CobolGoldenFileParityTest` compiles and runs the real COBOL pipeline (`GENDATA0` + `scripts/run-pipeline.sh`) with `cobc`, feeds the exact generated `accounts.dat` and `transactions.dat` into the Java Spring Boot platform, and verifies line-for-line parity across all 4 reports (`validation-errors.rpt`, `reconciliation.rpt`, `regulatory-reports.rpt`, `audit-integrity.rpt`), `master-audit-trail.dat`, all 29 updated account balances, and all 6 step return codes.

### Run Locally (H2 or PostgreSQL)
The application fails fast at startup unless an OAuth2/OIDC JWT issuer or JWK Set URI is configured:
```bash
# Default (in-memory H2)
SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI=https://idp.example.com/oauth2/default \
SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES=txn-processor \
mvn spring-boot:run

# PostgreSQL profile
SPRING_PROFILES_ACTIVE=postgres \
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/txnprocessor \
SPRING_DATASOURCE_USERNAME=txnprocessor \
SPRING_DATASOURCE_PASSWORD=secret \
SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI=https://idp.example.com/oauth2/default \
SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES=txn-processor \
mvn spring-boot:run
```

### Docker
```bash
cd java-platform
docker build -t enterprise/txn-processor:1.0.0 .
docker run -p 8080:8080 \
  -e SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI=https://idp.example.com/oauth2/default \
  -e SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES=txn-processor \
  enterprise/txn-processor:1.0.0
```

### REST API Endpoints & OAuth2/JWT Authentication
All `/api/v1/batches/**` endpoints are protected by Spring Security's stateless OAuth2/JWT Resource Server (`SecurityConfig`). Configure your OIDC/OAuth2 provider via standard Spring Boot environment variables:
- `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI` (or `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI`) — required at startup
- `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES` — expected JWT `aud` claim (defaults to `txn-processor`)

Required JWT scopes:
- `batch:read` (or `batch:write` / `batch:run` / `batch:admin`) — `GET /api/v1/batches`, `GET /api/v1/batches/{id}`, `GET /api/v1/batches/{id}/{accounts,transactions,errors,exceptions,audit}`
- `batch:write` (or `batch:admin`) — `POST /api/v1/batches`, `POST /api/v1/batches/{id}/{accounts,transactions,import}`
- `batch:run` (or `batch:admin`) — `POST /api/v1/batches/{id}/run`
- Public (unauthenticated): `GET /actuator/health`, `GET /actuator/health/**`, `GET /actuator/info` (for container readiness/liveness probes); other actuator endpoints require authentication.
