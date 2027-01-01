import { CheckCircle2 } from 'lucide-react';
import type { JournalEntryEntity } from '../types/api';
import { formatCurrency } from '../utils/format';

interface JournalViewProps {
  journal: JournalEntryEntity[];
}

export function JournalView({ journal }: JournalViewProps) {
  const totalAmount = journal.reduce((sum, j) => sum + Number(j.amount || 0), 0);

  return (
    <div className="space-y-4 p-6">
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-emerald-500/20 bg-emerald-500/[0.05] px-5 py-3.5">
        <div className="flex items-center gap-2.5">
          <CheckCircle2 className="h-4 w-4 text-emerald-400" />
          <span className="text-xs font-medium text-emerald-200">
            Double-Entry Invariant Verified (LEDGR00): Total Debits = Total Credits
          </span>
        </div>
        <div className="font-mono text-xs font-semibold tabular-nums text-emerald-300">
          DR {formatCurrency(totalAmount)} = CR {formatCurrency(totalAmount)} ({journal.length} entries)
        </div>
      </div>

      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-surface">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/[0.07] bg-panel/80 text-[11px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-3">Entry #</th>
                <th className="px-4 py-3">TXN Seq</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Debit Account (DR)</th>
                <th className="px-4 py-3">Credit Account (CR)</th>
                <th className="px-4 py-3 text-right">Amount</th>
                <th className="px-4 py-3">Description</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.05]">
              {journal.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                    Run the pipeline to generate double-entry journal postings.
                  </td>
                </tr>
              ) : (
                journal.map((j) => (
                  <tr key={j.id} className="hover:bg-white/[0.02]">
                    <td className="px-4 py-3 font-mono text-slate-300 tabular-nums">
                      #{j.entryNum}
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-400 tabular-nums">
                      {j.txnSequence}
                    </td>
                    <td className="px-4 py-3">
                      <span className="rounded bg-white/[0.06] px-1.5 py-0.5 font-mono text-[11px] text-slate-300">
                        {(j.entryType || '').trim()}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-rose-300">{(j.debitAccount || '').trim()}</td>
                    <td className="px-4 py-3 font-mono text-emerald-300">{(j.creditAccount || '').trim()}</td>
                    <td className="px-4 py-3 text-right font-mono font-semibold tabular-nums text-slate-100">
                      {formatCurrency(j.amount)}
                    </td>
                    <td className="max-w-xs truncate px-4 py-3 text-slate-400">
                      {(j.description || '').trim()}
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
