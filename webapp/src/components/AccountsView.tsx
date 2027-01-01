import { useMemo, useState } from 'react';
import { Plus, Search, X } from 'lucide-react';
import type { AccountEntity, AccountSubmission } from '../types/api';
import { formatCurrency, statusBadgeClass } from '../utils/format';

interface AccountsViewProps {
  accounts: AccountEntity[];
  canMutate: boolean;
  onAddAccount: (account: AccountSubmission) => Promise<void>;
}

const TIER_LABEL: Record<string, string> = {
  S: 'Standard',
  P: 'Premium',
  I: 'Institutional',
};

export function AccountsView({ accounts, canMutate, onAddAccount }: AccountsViewProps) {
  const [query, setQuery] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [showModal, setShowModal] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const [form, setForm] = useState<AccountSubmission>({
    accountNum: 'ACCT00000099',
    accountName: 'GLOBAL TREASURY PARTNERS',
    accountType: 'CHK',
    tier: 'P',
    status: 'A',
    currency: 'USD',
    openingBalance: 100000,
    dailyXfrLimit: 250000,
    overdraftLimit: 10000,
    riskWeight: 0.5,
    sectorCode: 'FINA',
    branchCode: 'NYC001',
  });

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return accounts.filter((a) => {
      if (typeFilter !== 'ALL' && a.accountType.trim() !== typeFilter) return false;
      if (!q) return true;
      return (
        a.accountNum.toLowerCase().includes(q) ||
        a.accountName.toLowerCase().includes(q) ||
        a.sectorCode.toLowerCase().includes(q)
      );
    });
  }, [accounts, query, typeFilter]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSubmitting(true);
    try {
      await onAddAccount(form);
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
              placeholder="Search account # or name..."
              className="w-64 rounded-lg border border-white/[0.08] bg-surface py-2 pl-9 pr-3 text-xs text-slate-100 placeholder-slate-500 focus:border-sky-500/50 focus:outline-none"
            />
          </div>
          <div className="flex rounded-lg border border-white/[0.08] bg-surface p-0.5 text-xs">
            {['ALL', 'CHK', 'SAV', 'LON', 'SUS', 'INT'].map((t) => (
              <button
                key={t}
                onClick={() => setTypeFilter(t)}
                className={`rounded-md px-2.5 py-1 font-mono text-[11px] transition ${
                  typeFilter === t
                    ? 'bg-sky-500/20 text-sky-300'
                    : 'text-slate-400 hover:text-slate-200'
                }`}
              >
                {t}
              </button>
            ))}
          </div>
        </div>

        <button
          onClick={() => setShowModal(true)}
          disabled={!canMutate}
          className="inline-flex items-center gap-1.5 rounded-lg bg-sky-500 px-3.5 py-2 text-xs font-semibold text-slate-950 transition hover:bg-sky-400 disabled:cursor-not-allowed disabled:opacity-40"
        >
          <Plus className="h-3.5 w-3.5" />
          Add Account
        </button>
      </div>

      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-surface">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/[0.07] bg-panel/80 text-[11px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-3">Account #</th>
                <th className="px-4 py-3">Holder Name</th>
                <th className="px-4 py-3">Type / Tier</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Opening</th>
                <th className="px-4 py-3 text-right">Current Balance</th>
                <th className="px-4 py-3 text-right">Daily DR / CR</th>
                <th className="px-4 py-3 text-right">OD Limit</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.05]">
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-4 py-10 text-center text-slate-500">
                    No accounts found in this batch.
                  </td>
                </tr>
              ) : (
                filtered.map((a) => {
                  const delta = Number(a.currentBalance) - Number(a.openingBalance);
                  return (
                    <tr key={a.id} className="hover:bg-white/[0.02]">
                      <td className="px-4 py-3 font-mono font-medium text-sky-300">
                        {a.accountNum.trim()}
                      </td>
                      <td className="px-4 py-3 font-medium text-slate-200">
                        {a.accountName.trim()}
                      </td>
                      <td className="px-4 py-3">
                        <span className="rounded bg-white/[0.06] px-1.5 py-0.5 font-mono text-[11px] text-slate-300">
                          {a.accountType.trim()}
                        </span>
                        <span className="ml-1.5 text-slate-400">
                          {TIER_LABEL[a.tier.trim()] || a.tier}
                        </span>
                      </td>
                      <td className="px-4 py-3">
                        <span
                          className={`rounded border px-1.5 py-0.5 font-mono text-[10px] ${statusBadgeClass(
                            a.status
                          )}`}
                        >
                          {a.status.trim()}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums text-slate-400">
                        {formatCurrency(a.openingBalance, a.currency)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono font-semibold tabular-nums text-slate-100">
                        {formatCurrency(a.currentBalance, a.currency)}
                        {delta !== 0 && (
                          <div
                            className={`text-[10px] ${
                              delta > 0 ? 'text-emerald-400' : 'text-rose-400'
                            }`}
                          >
                            {delta > 0 ? '+' : ''}
                            {formatCurrency(delta, a.currency)}
                          </div>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-[11px] tabular-nums text-slate-400">
                        <span className="text-rose-300">{formatCurrency(a.dailyDebitTotal, a.currency)}</span>
                        {' / '}
                        <span className="text-emerald-300">{formatCurrency(a.dailyCreditTotal, a.currency)}</span>
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums text-slate-400">
                        {formatCurrency(a.overdraftLimit, a.currency)}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {showModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-lg rounded-2xl border border-white/[0.1] bg-panel p-6 shadow-2xl">
            <div className="flex items-center justify-between border-b border-white/[0.07] pb-3">
              <h3 className="text-sm font-semibold text-slate-100">Add Account Record (ACTREC)</h3>
              <button onClick={() => setShowModal(false)} className="text-slate-400 hover:text-slate-200">
                <X className="h-4 w-4" />
              </button>
            </div>
            <form onSubmit={handleSubmit} className="mt-4 grid grid-cols-2 gap-3 text-xs">
              <div>
                <label className="text-slate-400">Account Number (max 12)</label>
                <input
                  required
                  maxLength={12}
                  value={form.accountNum}
                  onChange={(e) => setForm({ ...form, accountNum: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Account Name (max 30)</label>
                <input
                  required
                  maxLength={30}
                  value={form.accountName}
                  onChange={(e) => setForm({ ...form, accountName: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Account Type</label>
                <select
                  value={form.accountType}
                  onChange={(e) => setForm({ ...form, accountType: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 text-slate-100 focus:border-sky-500 focus:outline-none"
                >
                  <option value="CHK">CHK — Checking</option>
                  <option value="SAV">SAV — Savings</option>
                  <option value="LON">LON — Loan</option>
                  <option value="SUS">SUS — Suspense</option>
                  <option value="INT">INT — Internal</option>
                </select>
              </div>
              <div>
                <label className="text-slate-400">Fee Tier</label>
                <select
                  value={form.tier}
                  onChange={(e) => setForm({ ...form, tier: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 text-slate-100 focus:border-sky-500 focus:outline-none"
                >
                  <option value="S">S — Standard (0.15%)</option>
                  <option value="P">P — Premium (0.08%)</option>
                  <option value="I">I — Institutional (0.03%)</option>
                </select>
              </div>
              <div>
                <label className="text-slate-400">Opening Balance</label>
                <input
                  type="number"
                  step="0.01"
                  required
                  value={form.openingBalance}
                  onChange={(e) => setForm({ ...form, openingBalance: Number(e.target.value) })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Overdraft Limit</label>
                <input
                  type="number"
                  step="0.01"
                  value={form.overdraftLimit ?? 0}
                  onChange={(e) => setForm({ ...form, overdraftLimit: Number(e.target.value) })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Daily Transfer Limit</label>
                <input
                  type="number"
                  step="0.01"
                  value={form.dailyXfrLimit ?? 0}
                  onChange={(e) => setForm({ ...form, dailyXfrLimit: Number(e.target.value) })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 font-mono text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="text-slate-400">Status</label>
                <select
                  value={form.status}
                  onChange={(e) => setForm({ ...form, status: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-white/[0.1] bg-surface px-3 py-2 text-slate-100 focus:border-sky-500 focus:outline-none"
                >
                  <option value="A">A — Active</option>
                  <option value="F">F — Frozen</option>
                  <option value="C">C — Closed</option>
                  <option value="D">D — Dormant</option>
                </select>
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
                  {submitting ? 'Saving...' : 'Add Account'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
