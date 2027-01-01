import {
  Activity,
  AlertTriangle,
  ArrowLeftRight,
  BookOpen,
  FileText,
  KeyRound,
  Layers,
  Plus,
  RefreshCw,
  ShieldCheck,
  Wallet,
} from 'lucide-react';
import type { BatchRun, NavSection } from '../types/api';
import { formatTimestamp, rcBadgeClass, shortId, statusBadgeClass } from '../utils/format';

interface SidebarProps {
  activeSection: NavSection;
  onSelectSection: (section: NavSection) => void;
  batches: BatchRun[];
  selectedBatchId: string | null;
  onSelectBatch: (id: string) => void;
  onCreateBatch: () => void;
  creatingBatch: boolean;
  healthStatus: 'UP' | 'DOWN' | 'CHECKING';
  authMode: 'dev' | 'custom' | 'none';
  onOpenAuthModal: () => void;
  counts: {
    accounts: number;
    transactions: number;
    journal: number;
    errors: number;
    audit: number;
    reports: number;
  };
}

const NAV_ITEMS: { id: NavSection; label: string; icon: typeof Activity; countKey?: keyof SidebarProps['counts'] }[] = [
  { id: 'pipeline', label: 'Pipeline & Overview', icon: Activity },
  { id: 'accounts', label: 'Accounts', icon: Wallet, countKey: 'accounts' },
  { id: 'transactions', label: 'Transactions', icon: ArrowLeftRight, countKey: 'transactions' },
  { id: 'journal', label: 'Ledger & Journal', icon: BookOpen, countKey: 'journal' },
  { id: 'errors', label: 'Errors & Exceptions', icon: AlertTriangle, countKey: 'errors' },
  { id: 'audit', label: 'Audit Trail', icon: ShieldCheck, countKey: 'audit' },
  { id: 'reports', label: 'COBOL Reports', icon: FileText, countKey: 'reports' },
];

export function Sidebar({
  activeSection,
  onSelectSection,
  batches,
  selectedBatchId,
  onSelectBatch,
  onCreateBatch,
  creatingBatch,
  healthStatus,
  authMode,
  onOpenAuthModal,
  counts,
}: SidebarProps) {
  return (
    <aside className="flex h-screen w-72 shrink-0 flex-col border-r border-white/[0.07] bg-panel">
      {/* Brand Header */}
      <div className="flex items-center justify-between border-b border-white/[0.07] px-5 py-4">
        <div className="flex items-center gap-3">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-sky-500/25 to-indigo-500/25 ring-1 ring-sky-400/30">
            <Layers className="h-5 w-5 text-sky-400" />
          </div>
          <div>
            <h1 className="text-sm font-semibold tracking-tight text-slate-100">
              Enterprise TXN
            </h1>
            <p className="font-mono text-[11px] text-slate-400">COBOL → Java 17</p>
          </div>
        </div>
        <div
          title={`Backend health: ${healthStatus}`}
          className="flex items-center gap-1.5 rounded-full border border-white/[0.08] bg-surface px-2.5 py-1 text-[11px] font-medium text-slate-300"
        >
          <span
            className={`h-2 w-2 rounded-full ${
              healthStatus === 'UP'
                ? 'bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.7)]'
                : healthStatus === 'CHECKING'
                ? 'bg-amber-400 animate-pulse'
                : 'bg-rose-500'
            }`}
          />
          {healthStatus}
        </div>
      </div>

      {/* Primary Navigation */}
      <div className="px-3 pt-4 pb-3">
        <div className="px-2.5 pb-2 text-[10px] font-semibold uppercase tracking-widest text-slate-500">
          Console
        </div>
        <nav className="space-y-0.5">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeSection === item.id;
            const count = item.countKey ? counts[item.countKey] : undefined;
            return (
              <button
                key={item.id}
                onClick={() => onSelectSection(item.id)}
                className={`group flex w-full items-center justify-between rounded-lg px-2.5 py-2 text-left text-[13px] font-medium transition-all ${
                  active
                    ? 'bg-sky-500/15 text-sky-300 ring-1 ring-sky-500/25'
                    : 'text-slate-400 hover:bg-white/[0.04] hover:text-slate-200'
                }`}
              >
                <span className="flex items-center gap-2.5">
                  <Icon
                    className={`h-4 w-4 ${
                      active ? 'text-sky-400' : 'text-slate-500 group-hover:text-slate-300'
                    }`}
                  />
                  {item.label}
                </span>
                {count !== undefined && count > 0 && (
                  <span
                    className={`rounded-md px-1.5 py-0.5 font-mono text-[10px] tabular-nums ${
                      item.id === 'errors' && count > 0
                        ? 'bg-rose-500/15 text-rose-300'
                        : active
                        ? 'bg-sky-500/20 text-sky-200'
                        : 'bg-white/[0.06] text-slate-400'
                    }`}
                  >
                    {count}
                  </span>
                )}
              </button>
            );
          })}
        </nav>
      </div>

      {/* Batch Runs Selector Panel */}
      <div className="flex min-h-0 flex-1 flex-col border-t border-white/[0.07] px-3 pt-3">
        <div className="flex items-center justify-between px-2 pb-2">
          <span className="text-[10px] font-semibold uppercase tracking-widest text-slate-500">
            Batch Runs ({batches.length})
          </span>
          <button
            onClick={onCreateBatch}
            disabled={creatingBatch}
            className="inline-flex items-center gap-1 rounded-md bg-sky-500/15 px-2 py-1 text-[11px] font-medium text-sky-300 ring-1 ring-sky-500/30 transition hover:bg-sky-500/25 disabled:opacity-50"
          >
            {creatingBatch ? (
              <RefreshCw className="h-3 w-3 animate-spin" />
            ) : (
              <Plus className="h-3 w-3" />
            )}
            New
          </button>
        </div>

        <div className="flex-1 space-y-1.5 overflow-y-auto pr-1 pb-3">
          {batches.length === 0 ? (
            <div className="rounded-lg border border-dashed border-white/[0.08] bg-surface/50 px-3 py-4 text-center text-xs text-slate-500">
              No batch runs yet. Click <span className="text-sky-400">New</span> to start.
            </div>
          ) : (
            batches.map((b) => {
              const selected = b.batchRunId === selectedBatchId;
              return (
                <button
                  key={b.batchRunId}
                  onClick={() => onSelectBatch(b.batchRunId)}
                  className={`w-full rounded-lg border px-3 py-2.5 text-left transition ${
                    selected
                      ? 'border-sky-500/40 bg-surface shadow-[0_0_0_1px_rgba(56,189,248,0.12)]'
                      : 'border-white/[0.05] bg-surface/40 hover:border-white/[0.12] hover:bg-surface/80'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-semibold text-slate-200">
                      #{shortId(b.batchRunId)}
                    </span>
                    <span
                      className={`rounded border px-1.5 py-0.5 font-mono text-[10px] font-medium ${statusBadgeClass(
                        b.status
                      )}`}
                    >
                      {b.status}
                    </span>
                  </div>
                  <div className="mt-1.5 flex items-center justify-between text-[11px] text-slate-400">
                    <span>{formatTimestamp(b.createdAt)}</span>
                    {b.status !== 'CREATED' && (
                      <span
                        className={`rounded border px-1.5 py-0.2 font-mono text-[10px] ${rcBadgeClass(
                          b.finalRc
                        )}`}
                      >
                        RC={b.finalRc}
                      </span>
                    )}
                  </div>
                </button>
              );
            })
          )}
        </div>
      </div>

      {/* Auth / Token Footer */}
      <div className="border-t border-white/[0.07] p-3">
        <button
          onClick={onOpenAuthModal}
          className="flex w-full items-center justify-between rounded-lg border border-white/[0.07] bg-surface px-3 py-2.5 text-left transition hover:border-white/[0.15] hover:bg-elevated"
        >
          <div className="flex items-center gap-2.5">
            <div
              className={`flex h-7 w-7 items-center justify-center rounded-md ${
                authMode === 'none'
                  ? 'bg-rose-500/15 text-rose-400'
                  : 'bg-emerald-500/15 text-emerald-400'
              }`}
            >
              <KeyRound className="h-3.5 w-3.5" />
            </div>
            <div>
              <div className="text-xs font-medium text-slate-200">
                {authMode === 'dev'
                  ? 'OAuth2 Dev JWT'
                  : authMode === 'custom'
                  ? 'Bearer JWT Active'
                  : 'No Token Set'}
              </div>
              <div className="font-mono text-[10px] text-slate-500">
                {authMode === 'none' ? 'Click to authenticate' : 'batch:admin · Configure'}
              </div>
            </div>
          </div>
          <span className="text-[11px] text-slate-500">JWT</span>
        </button>
      </div>
    </aside>
  );
}
