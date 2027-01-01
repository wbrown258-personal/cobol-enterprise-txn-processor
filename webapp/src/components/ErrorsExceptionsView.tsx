import type { ErrorEntity, ExceptionEntity } from '../types/api';
import { formatCurrency, statusBadgeClass } from '../utils/format';

interface ErrorsExceptionsViewProps {
  errors: ErrorEntity[];
  exceptions: ExceptionEntity[];
}

export function ErrorsExceptionsView({ errors, exceptions }: ErrorsExceptionsViewProps) {
  return (
    <div className="space-y-6 p-6">
      {/* Validation & Processing Errors */}
      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-surface">
        <div className="flex items-center justify-between border-b border-white/[0.07] px-5 py-3.5">
          <div>
            <h3 className="text-sm font-semibold text-slate-100">
              Validation & Processing Errors (ERRREC · E01–E08)
            </h3>
            <p className="text-xs text-slate-400">
              Rejected records emitted by TXNVAL00 and TXNPRC00
            </p>
          </div>
          <span className="rounded-md bg-rose-500/15 px-2.5 py-1 font-mono text-xs text-rose-300">
            {errors.length} error{errors.length === 1 ? '' : 's'}
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/[0.07] bg-panel/80 text-[11px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-3">Program</th>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Severity</th>
                <th className="px-4 py-3">TXN Seq</th>
                <th className="px-4 py-3">Account</th>
                <th className="px-4 py-3 text-right">Amount</th>
                <th className="px-4 py-3">Message</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.05]">
              {errors.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-500">
                    No validation or processing errors recorded.
                  </td>
                </tr>
              ) : (
                errors.map((e) => (
                  <tr key={e.id} className="hover:bg-white/[0.02]">
                    <td className="px-4 py-3 font-mono text-sky-300">{(e.programId || '').trim()}</td>
                    <td className="px-4 py-3 font-mono font-semibold text-rose-300">
                      {(e.code || '').trim()}
                    </td>
                    <td className="px-4 py-3">
                      <span
                        className={`rounded border px-1.5 py-0.5 font-mono text-[10px] ${statusBadgeClass(
                          e.severity
                        )}`}
                      >
                        {(e.severity || '').trim()}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-300 tabular-nums">
                      #{e.txnSequence}
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-200">
                      {(e.sourceAccount || '').trim() || '—'}
                      {(e.targetAccount || '').trim() ? ` → ${e.targetAccount.trim()}` : ''}
                    </td>
                    <td className="px-4 py-3 text-right font-mono tabular-nums text-slate-200">
                      {formatCurrency(e.amount)}
                    </td>
                    <td className="px-4 py-3 text-slate-300">{(e.description || '').trim()}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Reconciliation Exceptions */}
      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-surface">
        <div className="flex items-center justify-between border-b border-white/[0.07] px-5 py-3.5">
          <div>
            <h3 className="text-sm font-semibold text-slate-100">
              Reconciliation Anomalies & Exceptions (RECON00)
            </h3>
            <p className="text-xs text-slate-400">
              Balance variances (&gt; $1.00), high daily volume (&gt; 50), &gt; 200% swings, and non-zero suspense
            </p>
          </div>
          <span className="rounded-md bg-amber-500/15 px-2.5 py-1 font-mono text-xs text-amber-300">
            {exceptions.length} exception{exceptions.length === 1 ? '' : 's'}
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/[0.07] bg-panel/80 text-[11px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Severity</th>
                <th className="px-4 py-3">Account</th>
                <th className="px-4 py-3 text-right">Observed</th>
                <th className="px-4 py-3 text-right">Threshold</th>
                <th className="px-4 py-3 text-right">Delta</th>
                <th className="px-4 py-3">Description</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.05]">
              {exceptions.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-500">
                    No reconciliation exceptions detected.
                  </td>
                </tr>
              ) : (
                exceptions.map((ex) => {
                  const delta = Number(ex.observedValue || 0) - Number(ex.thresholdValue || 0);
                  return (
                    <tr key={ex.id} className="hover:bg-white/[0.02]">
                      <td className="px-4 py-3 font-mono text-slate-200">{ex.exceptionType}</td>
                      <td className="px-4 py-3">
                        <span
                          className={`rounded border px-1.5 py-0.5 font-mono text-[10px] ${statusBadgeClass(
                            ex.severity
                          )}`}
                        >
                          {ex.severity}
                        </span>
                      </td>
                      <td className="px-4 py-3 font-mono text-sky-300">
                        {(ex.accountNum || '').trim()}
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums text-slate-200">
                        {formatCurrency(ex.observedValue)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums text-slate-300">
                        {formatCurrency(ex.thresholdValue)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono font-semibold tabular-nums text-amber-300">
                        {delta >= 0 ? '+' : ''}
                        {formatCurrency(delta)}
                      </td>
                      <td className="px-4 py-3 text-slate-300">{(ex.description || '').trim()}</td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
