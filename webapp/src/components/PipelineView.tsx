import {
  AlertTriangle,
  CheckCircle2,
  Database,
  FileUp,
  Play,
  RefreshCw,
  ShieldCheck,
  SkipForward,
  Sparkles,
  XCircle,
} from 'lucide-react';
import type {
  AccountEntity,
  AuditEntity,
  BatchRun,
  ErrorEntity,
  ExceptionEntity,
  JournalEntryEntity,
  StepSummary,
  TransactionEntity,
} from '../types/api';
import { formatCurrency, rcBadgeClass, statusBadgeClass } from '../utils/format';

interface PipelineViewProps {
  batch: BatchRun | null;
  accounts: AccountEntity[];
  transactions: TransactionEntity[];
  journal: JournalEntryEntity[];
  errors: ErrorEntity[];
  exceptions: ExceptionEntity[];
  audit: AuditEntity[];
  busyAction: string | null;
  onLoadDemo: () => void;
  onImportLegacy: () => void;
  onRunPipeline: () => void;
  onCreateBatch: () => void;
}

const PIPELINE_STAGES = [
  { programId: 'TXNVAL00', label: 'Validation', desc: 'Schema, bounds & DB dup check' },
  { programId: 'TXNPRC00', label: 'Processing', desc: 'DEP/WDR/XFR/FEE/INT posting' },
  { programId: 'LEDGR00', label: 'Ledger', desc: 'Double-entry GL invariant' },
  { programId: 'RECON00', label: 'Reconciliation', desc: '$1 tolerance & anomalies' },
  { programId: 'REGRPT00', label: 'Regulatory', desc: 'BSA large txns & Basel III CAR' },
  { programId: 'AUDIT00', label: 'Audit Chain', desc: 'Master trail & hash verify' },
];

function parseSteps(batch: BatchRun | null): StepSummary[] {
  if (!batch?.stepResultsJson) return [];
  try {
    return JSON.parse(batch.stepResultsJson) as StepSummary[];
  } catch {
    return [];
  }
}

export function PipelineView({
  batch,
  accounts,
  transactions,
  journal,
  errors,
  exceptions,
  audit,
  busyAction,
  onLoadDemo,
  onImportLegacy,
  onRunPipeline,
  onCreateBatch,
}: PipelineViewProps) {
  if (!batch) {
    return (
      <div className="flex h-full flex-col items-center justify-center p-10 text-center">
        <div className="mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-sky-500/15 ring-1 ring-sky-500/30">
          <Sparkles className="h-7 w-7 text-sky-400" />
        </div>
        <h2 className="text-xl font-semibold text-slate-100">
          Start a Financial Batch Run
        </h2>
        <p className="mt-2 max-w-md text-sm text-slate-400">
          Create a batch run to load accounts and transactions, import legacy fixed-width
          COBOL files, and execute the 6-stage JCL-gated pipeline.
        </p>
        <button
          onClick={onCreateBatch}
          className="mt-6 inline-flex items-center gap-2 rounded-lg bg-sky-500 px-5 py-2.5 text-sm font-semibold text-slate-950 transition hover:bg-sky-400"
        >
          Create First Batch Run
        </button>
      </div>
    );
  }

  const steps = parseSteps(batch);
  const stepByProgram = new Map(steps.map((s) => [s.programId, s]));
  const totalBalance = accounts.reduce((acc, a) => acc + Number(a.currentBalance || 0), 0);
  const totalTxnVolume = transactions.reduce((acc, t) => acc + Number(t.amount || 0), 0);
  const canMutate = batch.status === 'CREATED';

  return (
    <div className="space-y-6 p-6">
      {/* Action Header Card */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-white/[0.07] bg-surface p-5">
        <div>
          <div className="flex items-center gap-2.5">
            <h2 className="text-lg font-semibold text-slate-100">
              Batch Pipeline Execution
            </h2>
            <span
              className={`rounded-md border px-2 py-0.5 font-mono text-xs font-medium ${statusBadgeClass(
                batch.status
              )}`}
            >
              {batch.status}
            </span>
            {batch.status !== 'CREATED' && (
              <span
                className={`rounded-md border px-2 py-0.5 font-mono text-xs font-medium ${rcBadgeClass(
                  batch.finalRc
                )}`}
              >
                MAX RC={batch.finalRc}
              </span>
            )}
          </div>
          <p className="mt-1 font-mono text-xs text-slate-400">
            ID: {batch.batchRunId} · JCL Gating: COND=(8,LT)
            {batch.abortedAtStep ? ` · Aborted at ${batch.abortedAtStep}` : ''}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            onClick={onLoadDemo}
            disabled={!canMutate || busyAction !== null}
            className="inline-flex items-center gap-2 rounded-lg border border-white/[0.1] bg-elevated px-3.5 py-2 text-xs font-medium text-slate-200 transition hover:border-sky-500/40 hover:text-sky-200 disabled:cursor-not-allowed disabled:opacity-40"
          >
            {busyAction === 'demo' ? (
              <RefreshCw className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Database className="h-3.5 w-3.5 text-sky-400" />
            )}
            Load Demo Dataset
          </button>

          <button
            onClick={onImportLegacy}
            disabled={!canMutate || busyAction !== null}
            className="inline-flex items-center gap-2 rounded-lg border border-white/[0.1] bg-elevated px-3.5 py-2 text-xs font-medium text-slate-200 transition hover:border-indigo-500/40 hover:text-indigo-200 disabled:cursor-not-allowed disabled:opacity-40"
          >
            {busyAction === 'import' ? (
              <RefreshCw className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <FileUp className="h-3.5 w-3.5 text-indigo-400" />
            )}
            Import Legacy .dat
          </button>

          <button
            onClick={onRunPipeline}
            disabled={!canMutate || busyAction !== null}
            className="inline-flex items-center gap-2 rounded-lg bg-gradient-to-r from-sky-500 to-indigo-500 px-4 py-2 text-xs font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-indigo-400 disabled:cursor-not-allowed disabled:opacity-40"
          >
            {busyAction === 'run' ? (
              <RefreshCw className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Play className="h-3.5 w-3.5 fill-current" />
            )}
            Run 6-Stage Pipeline
          </button>
        </div>
      </div>

      {/* KPI Strip */}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <div className="rounded-xl border border-white/[0.07] bg-surface p-4">
          <div className="text-xs font-medium text-slate-400">Accounts Loaded</div>
          <div className="mt-2 font-mono text-2xl font-semibold tabular-nums text-slate-100">
            {accounts.length}
          </div>
          <div className="mt-1 font-mono text-[11px] tabular-nums text-emerald-400">
            {formatCurrency(totalBalance)} total
          </div>
        </div>

        <div className="rounded-xl border border-white/[0.07] bg-surface p-4">
          <div className="text-xs font-medium text-slate-400">Transactions</div>
          <div className="mt-2 font-mono text-2xl font-semibold tabular-nums text-slate-100">
            {transactions.length}
          </div>
          <div className="mt-1 font-mono text-[11px] tabular-nums text-sky-400">
            {formatCurrency(totalTxnVolume)} gross
          </div>
        </div>

        <div className="rounded-xl border border-white/[0.07] bg-surface p-4">
          <div className="text-xs font-medium text-slate-400">Journal Postings</div>
          <div className="mt-2 font-mono text-2xl font-semibold tabular-nums text-slate-100">
            {journal.length}
          </div>
          <div className="mt-1 font-mono text-[11px] text-slate-400">
            Double-entry DR = CR
          </div>
        </div>

        <div className="rounded-xl border border-white/[0.07] bg-surface p-4">
          <div className="text-xs font-medium text-slate-400">Errors / Audit Records</div>
          <div className="mt-2 flex items-baseline gap-2 font-mono text-2xl font-semibold tabular-nums">
            <span className={errors.length + exceptions.length > 0 ? 'text-amber-400' : 'text-emerald-400'}>
              {errors.length + exceptions.length}
            </span>
            <span className="text-sm text-slate-600">/</span>
            <span className="text-slate-100">{audit.length}</span>
          </div>
          <div className="mt-1 flex items-center gap-1 font-mono text-[11px] text-slate-400">
            <ShieldCheck className="h-3 w-3 text-emerald-400" />
            Hash-chained trail
          </div>
        </div>
      </div>

      {/* 6-Stage JCL Pipeline Visualizer */}
      <div className="rounded-xl border border-white/[0.07] bg-surface p-5">
        <div className="mb-4 flex items-center justify-between">
          <div>
            <h3 className="text-sm font-semibold text-slate-100">
              6-Stage COBOL-Parity Pipeline
            </h3>
            <p className="text-xs text-slate-400">
              Sequential execution with JCL <span className="font-mono text-slate-300">COND=(8,LT)</span> step gating
            </p>
          </div>
          <span className="rounded-md border border-white/[0.08] bg-panel px-2.5 py-1 font-mono text-[11px] text-slate-400">
            {steps.length} / 6 executed
          </span>
        </div>

        <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
          {PIPELINE_STAGES.map((stage, idx) => {
            const result = stepByProgram.get(stage.programId);
            const isSkipped = !result && batch.abortedAtStep !== null && batch.status === 'ABORTED';

            return (
              <div
                key={stage.programId}
                className={`rounded-xl border p-4 transition ${
                  result
                    ? result.returnCode === 0
                      ? 'border-emerald-500/25 bg-emerald-500/[0.04]'
                      : result.returnCode <= 4
                      ? 'border-amber-500/25 bg-amber-500/[0.04]'
                      : 'border-rose-500/30 bg-rose-500/[0.05]'
                    : 'border-white/[0.06] bg-panel/70'
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-[11px] text-slate-500">0{idx + 1}</span>
                      <span className="font-mono text-xs font-semibold text-sky-300">
                        {stage.programId}
                      </span>
                    </div>
                    <div className="mt-1 text-sm font-semibold text-slate-100">
                      {stage.label}
                    </div>
                    <div className="mt-0.5 text-xs text-slate-400">{stage.desc}</div>
                  </div>

                  {result ? (
                    <span
                      className={`inline-flex items-center gap-1 rounded-md border px-2 py-0.5 font-mono text-[11px] font-semibold ${rcBadgeClass(
                        result.returnCode
                      )}`}
                    >
                      {result.returnCode === 0 ? (
                        <CheckCircle2 className="h-3 w-3" />
                      ) : result.returnCode <= 4 ? (
                        <AlertTriangle className="h-3 w-3" />
                      ) : (
                        <XCircle className="h-3 w-3" />
                      )}
                      RC={result.returnCode}
                    </span>
                  ) : isSkipped ? (
                    <span className="inline-flex items-center gap-1 rounded-md border border-slate-700 bg-slate-800/70 px-2 py-0.5 font-mono text-[10px] text-slate-400">
                      <SkipForward className="h-3 w-3" />
                      SKIPPED
                    </span>
                  ) : (
                    <span className="rounded-md border border-white/[0.07] bg-white/[0.03] px-2 py-0.5 font-mono text-[10px] text-slate-500">
                      PENDING
                    </span>
                  )}
                </div>

                {result && Object.keys(result.metrics || {}).length > 0 && (
                  <div className="mt-3 grid grid-cols-2 gap-1.5 border-t border-white/[0.06] pt-2.5">
                    {Object.entries(result.metrics)
                      .slice(0, 4)
                      .map(([k, v]) => (
                        <div key={k} className="truncate text-[11px]">
                          <span className="text-slate-500">{k}: </span>
                          <span className="font-mono font-medium tabular-nums text-slate-200">
                            {String(v)}
                          </span>
                        </div>
                      ))}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
