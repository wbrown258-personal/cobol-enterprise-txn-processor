import { useCallback, useEffect, useState } from 'react';
import { CheckCircle2, KeyRound, RefreshCw, X, XCircle } from 'lucide-react';
import {
  api,
  DEMO_ACCOUNTS,
  DEMO_TRANSACTIONS,
  getStoredToken,
  setStoredToken,
} from './api/client';
import { AccountsView } from './components/AccountsView';
import { AuditView } from './components/AuditView';
import { ErrorsExceptionsView } from './components/ErrorsExceptionsView';
import { JournalView } from './components/JournalView';
import { PipelineView } from './components/PipelineView';
import { ReportsView } from './components/ReportsView';
import { Sidebar } from './components/Sidebar';
import { TransactionsView } from './components/TransactionsView';
import type {
  AccountEntity,
  AccountSubmission,
  AuditEntity,
  BatchRun,
  ErrorEntity,
  ExceptionEntity,
  JournalEntryEntity,
  NavSection,
  TransactionEntity,
  TransactionSubmission,
} from './types/api';
import { shortId } from './utils/format';

interface Toast {
  type: 'success' | 'error';
  message: string;
}

export default function App() {
  const [activeSection, setActiveSection] = useState<NavSection>('pipeline');
  const [healthStatus, setHealthStatus] = useState<'UP' | 'DOWN' | 'CHECKING'>('CHECKING');
  const [authMode, setAuthMode] = useState<'dev' | 'custom' | 'none'>('none');
  const [showAuthModal, setShowAuthModal] = useState(false);
  const [tokenInput, setTokenInput] = useState(getStoredToken());

  const [batches, setBatches] = useState<BatchRun[]>([]);
  const [selectedBatchId, setSelectedBatchId] = useState<string | null>(null);
  const [creatingBatch, setCreatingBatch] = useState(false);
  const [busyAction, setBusyAction] = useState<string | null>(null);
  const [toast, setToast] = useState<Toast | null>(null);

  const [accounts, setAccounts] = useState<AccountEntity[]>([]);
  const [transactions, setTransactions] = useState<TransactionEntity[]>([]);
  const [journal, setJournal] = useState<JournalEntryEntity[]>([]);
  const [errors, setErrors] = useState<ErrorEntity[]>([]);
  const [exceptions, setExceptions] = useState<ExceptionEntity[]>([]);
  const [audit, setAudit] = useState<AuditEntity[]>([]);
  const [auditStage, setAuditStage] = useState('MASTER');
  const [reports, setReports] = useState<Record<string, string>>({});

  const notify = useCallback((type: 'success' | 'error', message: string) => {
    setToast({ type, message });
    window.setTimeout(() => {
      setToast((prev) => (prev?.message === message ? null : prev));
    }, 4500);
  }, []);

  const loadBatchDetails = useCallback(
    async (batchId: string, stage = auditStage) => {
      try {
        const [accts, txns, jrn, errs, excs, aud, rpts] = await Promise.all([
          api.getAccounts(batchId),
          api.getTransactions(batchId),
          api.getJournal(batchId),
          api.getErrors(batchId),
          api.getExceptions(batchId),
          api.getAudit(batchId, stage),
          api.getReports(batchId),
        ]);
        setAccounts(accts);
        setTransactions(txns);
        setJournal(jrn);
        setErrors(errs);
        setExceptions(excs);
        setAudit(aud);
        setReports(rpts);
      } catch (err) {
        notify('error', err instanceof Error ? err.message : 'Failed to load batch data');
      }
    },
    [auditStage, notify]
  );

  const refreshBatches = useCallback(
    async (preferId?: string) => {
      try {
        const list = await api.listBatches();
        setBatches(list);
        const nextId = preferId ?? selectedBatchId ?? list[0]?.batchRunId ?? null;
        setSelectedBatchId(nextId);
        if (nextId) {
          await loadBatchDetails(nextId);
        }
      } catch (err) {
        notify('error', err instanceof Error ? err.message : 'Failed to fetch batches');
      }
    },
    [loadBatchDetails, notify, selectedBatchId]
  );

  // Bootstrap health + OAuth2 dev token on initial load
  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const h = await api.health();
        if (active) setHealthStatus(h.status === 'UP' ? 'UP' : 'DOWN');
      } catch {
        if (active) setHealthStatus('DOWN');
      }

      const existing = getStoredToken();
      if (existing) {
        if (active) setAuthMode('custom');
        await refreshBatches();
        return;
      }

      try {
        const dev = await api.fetchDevToken();
        setStoredToken(dev.access_token);
        if (active) {
          setTokenInput(dev.access_token);
          setAuthMode('dev');
        }
        await refreshBatches();
      } catch {
        if (active) setAuthMode('none');
      }
    })();
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const selectedBatch = batches.find((b) => b.batchRunId === selectedBatchId) ?? null;

  async function handleCreateBatch() {
    setCreatingBatch(true);
    try {
      const created = await api.createBatch();
      await refreshBatches(created.batchRunId);
      setActiveSection('pipeline');
      notify('success', `Created batch #${shortId(created.batchRunId)}`);
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Could not create batch');
    } finally {
      setCreatingBatch(false);
    }
  }

  async function handleLoadDemo() {
    if (!selectedBatchId) return;
    setBusyAction('demo');
    try {
      await api.submitAccounts(selectedBatchId, DEMO_ACCOUNTS);
      await api.submitTransactions(selectedBatchId, DEMO_TRANSACTIONS);
      await loadBatchDetails(selectedBatchId);
      notify(
        'success',
        `Loaded ${DEMO_ACCOUNTS.length} accounts & ${DEMO_TRANSACTIONS.length} demo transactions`
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Failed to load demo dataset');
    } finally {
      setBusyAction(null);
    }
  }

  async function handleImportLegacy() {
    if (!selectedBatchId) return;
    setBusyAction('import');
    try {
      const res = await api.importLegacyFiles(selectedBatchId);
      await loadBatchDetails(selectedBatchId);
      notify(
        'success',
        `Imported ${res.accountsImported} accounts & ${res.transactionsImported} legacy transactions`
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Legacy import failed');
    } finally {
      setBusyAction(null);
    }
  }

  async function handleRunPipeline() {
    if (!selectedBatchId) return;
    setBusyAction('run');
    try {
      const result = await api.runBatch(selectedBatchId);
      await refreshBatches(selectedBatchId);
      notify(
        'success',
        `Pipeline finished: ${result.status} (RC=${result.finalReturnCode}, ${result.steps.length}/6 stages)`
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Pipeline execution failed');
    } finally {
      setBusyAction(null);
    }
  }

  async function handleAddAccount(account: AccountSubmission) {
    if (!selectedBatchId) return;
    try {
      await api.submitAccounts(selectedBatchId, [account]);
      await loadBatchDetails(selectedBatchId);
      notify('success', `Added account ${account.accountNum}`);
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Failed to add account');
      throw err;
    }
  }

  async function handleAddTransaction(txn: TransactionSubmission) {
    if (!selectedBatchId) return;
    try {
      await api.submitTransactions(selectedBatchId, [txn]);
      await loadBatchDetails(selectedBatchId);
      notify('success', `Submitted transaction #${txn.sequenceNum}`);
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Failed to submit transaction');
      throw err;
    }
  }

  async function handleStageChange(nextStage: string) {
    setAuditStage(nextStage);
    if (selectedBatchId) {
      try {
        const aud = await api.getAudit(selectedBatchId, nextStage);
        setAudit(aud);
      } catch (err) {
        notify('error', err instanceof Error ? err.message : 'Failed to load audit stage');
      }
    }
  }

  async function handleRefreshDevToken() {
    try {
      const dev = await api.fetchDevToken();
      setStoredToken(dev.access_token);
      setTokenInput(dev.access_token);
      setAuthMode('dev');
      setShowAuthModal(false);
      await refreshBatches();
      notify('success', 'Issued fresh OAuth2 Dev JWT');
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Dev token unavailable');
    }
  }

  async function handleSaveCustomToken(e: React.FormEvent) {
    e.preventDefault();
    const cleaned = tokenInput.trim().replace(/^Bearer\s+/i, '');
    setStoredToken(cleaned);
    setAuthMode(cleaned ? 'custom' : 'none');
    setShowAuthModal(false);
    if (cleaned) {
      await refreshBatches();
      notify('success', 'Bearer JWT saved');
    } else {
      setBatches([]);
      setSelectedBatchId(null);
      setAccounts([]);
      setTransactions([]);
      setJournal([]);
      setErrors([]);
      setExceptions([]);
      setAudit([]);
      setReports({});
      notify('success', 'Bearer JWT cleared');
    }
  }

  const sectionTitle: Record<NavSection, string> = {
    pipeline: 'Pipeline & Overview',
    accounts: 'Account Master Ledger',
    transactions: 'Transaction Queue & History',
    journal: 'Double-Entry General Ledger',
    errors: 'Errors & Reconciliation Exceptions',
    audit: 'Tamper-Evident Audit Trail',
    reports: 'COBOL-Parity Reports',
  };

  return (
    <div className="flex h-screen overflow-hidden bg-canvas text-slate-100">
      <Sidebar
        activeSection={activeSection}
        onSelectSection={setActiveSection}
        batches={batches}
        selectedBatchId={selectedBatchId}
        onSelectBatch={(id) => {
          setSelectedBatchId(id);
          void loadBatchDetails(id);
        }}
        onCreateBatch={handleCreateBatch}
        creatingBatch={creatingBatch}
        healthStatus={healthStatus}
        authMode={authMode}
        onOpenAuthModal={() => setShowAuthModal(true)}
        counts={{
          accounts: accounts.length,
          transactions: transactions.length,
          journal: journal.length,
          errors: errors.length + exceptions.length,
          audit: audit.length,
          reports: Object.keys(reports).length,
        }}
      />

      {/* Main Content Area */}
      <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
        <header className="flex h-14 shrink-0 items-center justify-between border-b border-white/[0.07] bg-panel/60 px-6 backdrop-blur">
          <div className="flex items-center gap-3">
            <h2 className="text-sm font-semibold text-slate-100">
              {sectionTitle[activeSection]}
            </h2>
            {selectedBatch && (
              <span className="rounded-md border border-white/[0.08] bg-surface px-2 py-0.5 font-mono text-[11px] text-slate-400">
                Batch #{shortId(selectedBatch.batchRunId)}
              </span>
            )}
          </div>

          <button
            onClick={() => selectedBatchId && void refreshBatches(selectedBatchId)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/[0.08] bg-surface px-3 py-1.5 text-xs font-medium text-slate-300 transition hover:border-white/[0.15] hover:text-slate-100"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </button>
        </header>

        <main className="flex-1 overflow-y-auto">
          {activeSection === 'pipeline' && (
            <PipelineView
              batch={selectedBatch}
              accounts={accounts}
              transactions={transactions}
              journal={journal}
              errors={errors}
              exceptions={exceptions}
              audit={audit}
              busyAction={busyAction}
              onLoadDemo={handleLoadDemo}
              onImportLegacy={handleImportLegacy}
              onRunPipeline={handleRunPipeline}
              onCreateBatch={handleCreateBatch}
            />
          )}
          {activeSection === 'accounts' && (
            <AccountsView
              accounts={accounts}
              canMutate={selectedBatch?.status === 'CREATED'}
              onAddAccount={handleAddAccount}
            />
          )}
          {activeSection === 'transactions' && (
            <TransactionsView
              transactions={transactions}
              canMutate={selectedBatch?.status === 'CREATED'}
              onAddTransaction={handleAddTransaction}
            />
          )}
          {activeSection === 'journal' && <JournalView journal={journal} />}
          {activeSection === 'errors' && (
            <ErrorsExceptionsView errors={errors} exceptions={exceptions} />
          )}
          {activeSection === 'audit' && (
            <AuditView
              audit={audit}
              stage={auditStage}
              onChangeStage={handleStageChange}
            />
          )}
          {activeSection === 'reports' && <ReportsView reports={reports} />}
        </main>
      </div>

      {/* Auth Configuration Modal */}
      {showAuthModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-white/[0.1] bg-panel p-6 shadow-2xl">
            <div className="flex items-center justify-between border-b border-white/[0.07] pb-3">
              <div className="flex items-center gap-2">
                <KeyRound className="h-4 w-4 text-sky-400" />
                <h3 className="text-sm font-semibold text-slate-100">
                  OAuth2 / JWT Authentication
                </h3>
              </div>
              <button
                onClick={() => setShowAuthModal(false)}
                className="text-slate-400 hover:text-slate-200"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <form onSubmit={handleSaveCustomToken} className="mt-4 space-y-4 text-xs">
              <div>
                <label className="text-slate-400">
                  Bearer Access Token (OIDC / OAuth2 JWT with <span className="font-mono">batch:*</span> scopes)
                </label>
                <textarea
                  rows={4}
                  value={tokenInput}
                  onChange={(e) => setTokenInput(e.target.value)}
                  placeholder="eyJhbGciOiJSUzI1NiIs..."
                  className="mt-1.5 w-full rounded-lg border border-white/[0.1] bg-surface p-3 font-mono text-[11px] text-slate-100 focus:border-sky-500 focus:outline-none"
                />
              </div>

              <div className="flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={handleRefreshDevToken}
                  className="rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-3 py-2 font-medium text-emerald-300 hover:bg-emerald-500/20"
                >
                  Issue Local Dev JWT
                </button>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => setShowAuthModal(false)}
                    className="rounded-lg border border-white/[0.1] px-3.5 py-2 text-slate-300 hover:bg-white/[0.04]"
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="rounded-lg bg-sky-500 px-4 py-2 font-semibold text-slate-950 hover:bg-sky-400"
                  >
                    Save Token
                  </button>
                </div>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Toast Notification */}
      {toast && (
        <div
          className={`fixed bottom-5 right-5 z-50 flex items-center gap-2.5 rounded-xl border px-4 py-3 text-xs font-medium shadow-2xl backdrop-blur ${
            toast.type === 'success'
              ? 'border-emerald-500/30 bg-emerald-950/90 text-emerald-200'
              : 'border-rose-500/30 bg-rose-950/90 text-rose-200'
          }`}
        >
          {toast.type === 'success' ? (
            <CheckCircle2 className="h-4 w-4 text-emerald-400" />
          ) : (
            <XCircle className="h-4 w-4 text-rose-400" />
          )}
          {toast.message}
        </div>
      )}
    </div>
  );
}
