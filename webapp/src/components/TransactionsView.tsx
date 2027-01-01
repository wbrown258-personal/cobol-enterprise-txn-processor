import { useMemo, useState } from 'react';
import { Plus, Search, X } from 'lucide-react';
import type { TransactionEntity, TransactionSubmission } from '../types/api';
import { formatCurrency, statusBadgeClass } from '../utils/format';

interface TransactionsViewProps {
  transactions: TransactionEntity[];
  canMutate: boolean;
  onAddTransaction: (txn: TransactionSubmission) => Promise<void>;
}

const TXN_TYPES = ['ALL', 'DEP', 'WDR', 'XFR', 'FEE', 'INT', 'ADJ'];

function currentDateTimeStrings(): { date: string; time: string } {
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  const date = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}`;
  const time = `${pad(now.getHours())}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
  return { date, time };
}

export function TransactionsView({
  transactions,
  canMutate,
  onAddTransaction,
}: TransactionsViewProps) {
  const [query, setQuery] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [showModal, setShowModal] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const nextSeq = useMemo(
    () => (transactions.length ? Math.max(...transactions.map((t) => t.sequenceNum)) + 1 : 1001),
    [transactions]
  );

  const [form, setForm] = useState<TransactionSubmission>(() => {
    const { date, time } = currentDateTimeStrings();
    return {
      sequenceNum: nextSeq,
      date,
      time,
      type: 'DEP',
      sourceAccount: 'ACCT00000001',
      targetAccount: '',
      amount: 25000,
      currency: 'USD',
      description: 'API WIRE DEPOSIT',
      operatorId: 'OP001',
      branchCode: 'NYC001',
      reasonCode: '',
      batchId: 1,
    };
  });

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return transactions.filter((t) => {
      if (typeFilter !== 'ALL' && t.type.trim() !== typeFilter) return false;
      if (statusFilter !== 'ALL' && t.status.trim() !== statusFilter) return false;
      if (!q) return true;
      return (
        String(t.sequenceNum).includes(q) ||
        t.sourceAccount.toLowerCase().includes(q) ||
        t.targetAccount.toLowerCase().includes(q) ||
        t.description.toLowerCase().includes(q)
      );
    });
  }, [transactions, query, typeFilter, statusFilter]);

  function openModal() {
    const { date, time } = currentDateTimeStrings();
    setForm((prev) => ({ ...prev, sequenceNum: nextSeq, date, time }));
    setShowModal(true);
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSubmitting(true);
    try {
      await onAddTransaction(form);
      setShowModal(false);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-4 p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2.5">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-500" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search seq, account, description..."
              className="w-64 rounded-lg border border-white/[0.08] bg-surface py-2 pl-9 pr-3 text-xs text-slate-100 placeholder-slate-500 focus:border-sky-500/50 focus:outline-none"
            />
          </div>

          <div className="flex rounded-lg border border-white/[0.08] bg-surface p-0.5 text-xs">
            {TXN_TYPES.map((t) => (
              <button
                key={t}
                onClick={() => setTypeFilter(t)}
                className={`rounded-md px-2 py-1 font-mono text-[11px] transition ${
                  typeFilter === t
                    ? 'bg-sky-500/20 text-sky-300'
                    : 'text-slate-400 hover:text-slate-200'
                }`}
              >
                {t}
              </button>
            ))}
          </div>

          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="rounded-lg border border-white/[0.08] bg-surface px-2.5 py-2 font-mono text-xs text-slate-300 focus:border-sky-500/50 focus:outline-none"
          >
            <option value="ALL">Status: ALL</option>
            <option value="P">P — Pending</option>
            <option value="V">V — Validated</option>
            <option value="C">C — Completed</option>
            <option value="R">R — Rejected</option>
          </select>
        </div>

        <button
          onClick={openModal}
          disabled={!canMutate}
          className="inline-flex items-center gap-1.5 rounded-lg bg-sky-500 px-3.5 py-2 text-xs font-semibold text-slate-950 transition hover:bg-sky-400 disabled:cursor-not-allowed disabled:opacity-40"
        >
          <Plus className="h-3.5 w-3.5" />
          Submit Transaction
        </button>
      </div>

      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-surface">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/[0.07] bg-panel/80 text-[11px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-3">Seq</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Source → Target</th>
                <th className="px-4 py-3 text-right">Amount</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Error</th>
                <th className="px-4 py-3">Description</th>
                <th className="px-4 py-3">Operator</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.05]">
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-4 py-10 text-center text-slate-500">
                    No transactions match the current filter.
                  </td>
                </tr>
              ) : (
                filtered.map((t) => (
                  <tr key={t.id} className="hover:bg-white/[0.02]">
                    <td className="px-4 py-3 font-mono text-slate-300 tabular-nums">
                      #{t.sequenceNum}
                    </td>
                    <td className="px-4 py-3">
                      <span className="rounded bg-indigo-500/15 px-1.5 py-0.5 font-mono text-[11px] font-medium text-indigo-300">
                        {t.type.trim()}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-200">
                      <span className="text-sky-300">{t.sourceAccount.trim()}</span>
                      {t.targetAccount.trim() && (
                        <>
                          <span className="mx-1.5 text-slate-500">→</span>
                          <span className="text-emerald-300">{t.targetAccount.trim()}</span>
                        </>
                      )}
                    </td>
                    <td className="px-4 py-3 text-right font-mono font-semibold tabular-nums text-slate-100">
                      {formatCurrency(t.amount, t.currency)}
                    </td>
                    <td className="px-4 py-3">
                      <span
                        className={`rounded border px-1.5 py-0.5 font-mono text-[10px] ${statusBadgeClass(
                          t.status
                        )}`}
                      >
                        {t.status.trim()}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-rose-400">
                      {t.errorCode.trim() || '—'}
                    </td>
                    <td className="max-w-xs truncate px-4 py-3 text-slate-300">
                      {t.description.trim()}
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-400">
                      {t.operatorId.trim()}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {showModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-lg rounded-2xl border border-white/[0.1] bg-panel p-6 shadow-2xl">
            <div className="flex items-center justify-between border-b border-white/[0.07] pb-3">
              <h3 className="text-sm font-semibold text-slate-100">Submit Transaction (TXNREC)</h3>
              <button onClick={() => setShowModal(false)} className="text-slate-400 hover:text-slate-200">
                <X className="h-4 w-4" />
              </button>
            </div>
            <form onSubmit={handleSubmit} className="mt-4 grid grid-cols-2 gap-3 text-xs">
              <div>
                <label className="text-slate-400">Sequence Number</label>
                <input
                  type="number"
                  required
                  value={form.sequenceNum}
                  onChange={(e) => setForm({ ...form, sequenceNum: Number(e.target.value) })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Type</label>
                <select
                  value={form.type}
                  onChange={(e) => setForm({ ...form, type: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 text-slate-100 focus:border-sky-500 focus:outline-none"
                >
                  <option value="DEP">DEP — Deposit</option>
                  <option value="WDR">WDR — Withdrawal</option>
                  <option value="XFR">XFR — Transfer</option>
                  <option value="FEE">FEE — Fee Assessment</option>
                  <option value="INT">INT — Interest Accrual</option>
                  <option value="ADJ">ADJ — Adjustment</option>
                </select>
              </div>
              <div>
                <label className="text-slate-400">Source Account (max 12)</label>
                <input
                  required
                  maxLength={12}
                  value={form.sourceAccount}
                  onChange={(e) => setForm({ ...form, sourceAccount: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Target Account (XFR only)</label>
                <input
                  maxLength={12}
                  value={form.targetAccount || ''}
                  onChange={(e) => setForm({ ...form, targetAccount: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Amount (USD)</label>
                <input
                  type="number"
                  step="0.01"
                  required
                  value={form.amount}
                  onChange={(e) => setForm({ ...form, amount: Number(e.target.value) })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Date (YYYYMMDD)</label>
                <input
                  required
                  maxLength={8}
                  pattern="\d{8}"
                  value={form.date}
                  onChange={(e) => setForm({ ...form, date: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Time (HHMMSS)</label>
                <input
                  required
                  maxLength={6}
                  pattern="\d{6}"
                  value={form.time}
                  onChange={(e) => setForm({ ...form, time: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Operator ID (max 8)</label>
                <input
                  maxLength={8}
                  value={form.operatorId || ''}
                  onChange={(e) => setForm({ ...form, operatorId: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">
                  Reason Code (max 4{form.type === 'ADJ' ? ', required for ADJ' : ''})
                </label>
                <input
                  maxLength={4}
                  required={form.type === 'ADJ'}
                  placeholder={form.type === 'ADJ' ? 'e.g. CORR' : 'Optional'}
                  value={form.reasonCode || ''}
                  onChange={(e) => setForm({ ...form, reasonCode: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div className="col-span-2">
                <label className="text-slate-400">Description (max 40)</label>
                <input
                  maxLength={40}
                  value={form.description || ''}
                  onChange={(e) => setForm({ ...form, description: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div className="col-span-2 mt-2 flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setShowModal(false)}
                  className="rounded-lg border border-white/[0.1] px-4 py-2 text-slate-300 hover:bg-white/[0.04]"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="rounded-lg bg-sky-500 px-4 py-2 font-semibold text-slate-950 hover:bg-sky-400 disabled:opacity-50"
                >
                  {submitting ? 'Submitting...' : 'Submit Transaction'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
