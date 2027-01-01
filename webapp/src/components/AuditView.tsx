import { ShieldCheck } from 'lucide-react';
import type { AuditEntity } from '../types/api';
import { formatCurrency } from '../utils/format';

interface AuditViewProps {
  audit: AuditEntity[];
  stage: string;
  onChangeStage: (stage: string) => void;
}

const STAGES = ['MASTER', 'TXNVAL00', 'TXNPRC00', 'LEDGR00', 'RECON00', 'REGRPT00'];

export function AuditView({ audit, stage, onChangeStage }: AuditViewProps) {
  return (
    <div className="space-y-4 p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap rounded-lg border border-white/[0.08] bg-surface p-0.5">
          {STAGES.map((s) => (
            <button
              key={s}
              onClick={() => onChangeStage(s)}
              className={`rounded-md px-3 py-1.5 font-mono text-xs transition ${
                stage === s
                  ? 'bg-sky-500/20 text-sky-300'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              {s}
            </button>
          ))}
        </div>

        <div className="inline-flex items-center gap-2 rounded-lg border border-emerald-500/25 bg-emerald-500/10 px-3 py-1.5 text-xs font-medium text-emerald-300">
          <ShieldCheck className="h-4 w-4" />
          {audit.length} hash-chained audit records
        </div>
      </div>

      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-surface">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/[0.07] bg-panel/80 text-[11px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-3">Seq</th>
                <th className="px-4 py-3">Program</th>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Account</th>
                <th className="px-4 py-3 text-right">Amount</th>
                <th className="px-4 py-3">Detail</th>
                <th className="px-4 py-3">Prev → Curr Hash</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.05]">
              {audit.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                    No audit trail records for stage {stage}.
                  </td>
                </tr>
              ) : (
                audit.map((a) => (
                  <tr key={a.id} className="hover:bg-white/[0.02]">
                    <td className="px-4 py-2.5 font-mono text-slate-400 tabular-nums">
                      #{a.sequenceNum}
                    </td>
                    <td className="px-4 py-2.5 font-mono text-sky-300">{(a.programId || '').trim()}</td>
                    <td className="px-4 py-2.5">
                      <span className="rounded bg-white/[0.06] px-1.5 py-0.5 font-mono text-[11px] text-slate-200">
                        {(a.actionCode || '').trim()}
                      </span>
                    </td>
                    <td className="px-4 py-2.5 font-mono text-slate-300">
                      {(a.accountNum || '').trim() || '—'}
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono tabular-nums text-slate-200">
                      {formatCurrency(a.amount)}
                    </td>
                    <td className="max-w-xs truncate px-4 py-2.5 text-slate-400">
                      {(a.description || '').trim()}
                    </td>
                    <td className="px-4 py-2.5 font-mono text-[11px] text-slate-400">
                      <span className="text-slate-500">{(a.prevHash || '').trim().slice(0, 8)}</span>
                      <span className="mx-1 text-slate-600">→</span>
                      <span className="text-emerald-300">{(a.currHash || '').trim().slice(0, 12)}</span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
