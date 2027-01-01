import type {
  AccountEntity,
  AccountSubmission,
  AuditEntity,
  BatchRun,
  ErrorEntity,
  ExceptionEntity,
  JournalEntryEntity,
  PipelineExecutionResult,
  TransactionEntity,
  TransactionSubmission,
} from '../types/api';

const TOKEN_STORAGE_KEY = 'txn_processor_jwt';

export function getStoredToken(): string {
  return localStorage.getItem(TOKEN_STORAGE_KEY) || '';
}

export function setStoredToken(token: string): void {
  if (token) {
    localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
  }
}

async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  const token = getStoredToken();
  const headers = new Headers(init?.headers);
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  if (init?.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const res = await fetch(path, { ...init, headers });
  if (!res.ok) {
    let detail = `${res.status} ${res.statusText}`;
    try {
      const body = await res.json();
      detail = body.message || body.error || detail;
    } catch {
      // keep status text
    }
    throw new Error(detail);
  }
  return res.json() as Promise<T>;
}

export const api = {
  health: async (): Promise<{ status: string }> => {
    const res = await fetch('/actuator/health');
    if (!res.ok) throw new Error('Health check failed');
    return res.json();
  },

  fetchDevToken: async (): Promise<{ access_token: string; scope: string; expires_in: number }> => {
    const res = await fetch('/api/v1/dev/token', { method: 'POST' });
    if (!res.ok) {
      throw new Error('Dev token endpoint unavailable (backend not running with dev profile)');
    }
    return res.json();
  },

  listBatches: () => apiFetch<BatchRun[]>('/api/v1/batches'),

  createBatch: () =>
    apiFetch<{ batchRunId: string; status: string }>('/api/v1/batches', {
      method: 'POST',
    }),

  getBatch: (id: string) => apiFetch<BatchRun>(`/api/v1/batches/${id}`),

  submitAccounts: (id: string, accounts: AccountSubmission[]) =>
    apiFetch<{ batchRunId: string; accountsAdded: number }>(`/api/v1/batches/${id}/accounts`, {
      method: 'POST',
      body: JSON.stringify(accounts),
    }),

  submitTransactions: (id: string, txns: TransactionSubmission[]) =>
    apiFetch<{ batchRunId: string; transactionsAdded: number }>(
      `/api/v1/batches/${id}/transactions`,
      {
        method: 'POST',
        body: JSON.stringify(txns),
      }
    ),

  importLegacyFiles: (id: string, accountsFile?: string, transactionsFile?: string) =>
    apiFetch<{ batchRunId: string; accountsImported: number; transactionsImported: number }>(
      `/api/v1/batches/${id}/import`,
      {
        method: 'POST',
        body: JSON.stringify({
          accountsFile: accountsFile || null,
          transactionsFile: transactionsFile || null,
        }),
      }
    ),

  runBatch: (id: string) =>
    apiFetch<PipelineExecutionResult>(`/api/v1/batches/${id}/run`, {
      method: 'POST',
    }),

  getAccounts: (id: string) => apiFetch<AccountEntity[]>(`/api/v1/batches/${id}/accounts`),

  getTransactions: (id: string) =>
    apiFetch<TransactionEntity[]>(`/api/v1/batches/${id}/transactions`),

  getJournal: (id: string) => apiFetch<JournalEntryEntity[]>(`/api/v1/batches/${id}/journal`),

  getErrors: (id: string) => apiFetch<ErrorEntity[]>(`/api/v1/batches/${id}/errors`),

  getExceptions: (id: string) => apiFetch<ExceptionEntity[]>(`/api/v1/batches/${id}/exceptions`),

  getAudit: (id: string, stage = 'MASTER') =>
    apiFetch<AuditEntity[]>(`/api/v1/batches/${id}/audit?stage=${encodeURIComponent(stage)}`),

  getReports: (id: string) => apiFetch<Record<string, string>>(`/api/v1/batches/${id}/reports`),
};

export const DEMO_ACCOUNTS: AccountSubmission[] = [
  {
    accountNum: 'ACCT00000001',
    accountName: 'APEX CAPITAL HOLDINGS',
    accountType: 'CHK',
    tier: 'I',
    status: 'A',
    currency: 'USD',
    openingBalance: 1250000.0,
    dailyXfrLimit: 500000.0,
    overdraftLimit: 50000.0,
    riskWeight: 0.5,
    sectorCode: 'FINA',
    openDate: '20190315',
    branchCode: 'NYC001',
  },
  {
    accountNum: 'ACCT00000002',
    accountName: 'MERIDIAN TREASURY CORP',
    accountType: 'SAV',
    tier: 'P',
    status: 'A',
    currency: 'USD',
    openingBalance: 420000.0,
    dailyXfrLimit: 250000.0,
    overdraftLimit: 10000.0,
    riskWeight: 0.2,
    sectorCode: 'TECH',
    openDate: '20200601',
    branchCode: 'SFO002',
  },
  {
    accountNum: 'ACCT00000003',
    accountName: 'NORTHSTAR LOGISTICS LLC',
    accountType: 'CHK',
    tier: 'S',
    status: 'A',
    currency: 'USD',
    openingBalance: 85000.0,
    dailyXfrLimit: 50000.0,
    overdraftLimit: 5000.0,
    riskWeight: 1.0,
    sectorCode: 'INDU',
    openDate: '20210910',
    branchCode: 'CHI003',
  },
  {
    accountNum: 'ACCT00000004',
    accountName: 'VERIDIAN HEALTH SYSTEMS',
    accountType: 'SAV',
    tier: 'I',
    status: 'A',
    currency: 'USD',
    openingBalance: 2750000.0,
    dailyXfrLimit: 1000000.0,
    overdraftLimit: 0.0,
    riskWeight: 0.2,
    sectorCode: 'HLTH',
    openDate: '20180120',
    branchCode: 'BOS004',
  },
  {
    accountNum: 'ACCT00000005',
    accountName: 'CASCADE RETAIL VENTURES',
    accountType: 'CHK',
    tier: 'S',
    status: 'F',
    currency: 'USD',
    openingBalance: 14500.0,
    dailyXfrLimit: 10000.0,
    overdraftLimit: 1000.0,
    riskWeight: 1.0,
    sectorCode: 'RETL',
    openDate: '20220411',
    branchCode: 'SEA005',
  },
  {
    accountNum: 'SUSPENSE0001',
    accountName: 'INTERNAL SUSPENSE ACCT',
    accountType: 'SUS',
    tier: 'I',
    status: 'A',
    currency: 'USD',
    openingBalance: 0.0,
    dailyXfrLimit: 0.0,
    overdraftLimit: 99999999.0,
    riskWeight: 0.0,
    sectorCode: 'INTL',
    openDate: '20150101',
    branchCode: 'HQ0001',
  },
  {
    accountNum: 'FEREVENUE001',
    accountName: 'FEE REVENUE LEDGER',
    accountType: 'INT',
    tier: 'I',
    status: 'A',
    currency: 'USD',
    openingBalance: 0.0,
    dailyXfrLimit: 0.0,
    overdraftLimit: 99999999.0,
    riskWeight: 0.0,
    sectorCode: 'INTL',
    openDate: '20150101',
    branchCode: 'HQ0001',
  },
  {
    accountNum: 'INTEXPENS001',
    accountName: 'INTEREST EXPENSE LEDGER',
    accountType: 'INT',
    tier: 'I',
    status: 'A',
    currency: 'USD',
    openingBalance: 0.0,
    dailyXfrLimit: 0.0,
    overdraftLimit: 99999999.0,
    riskWeight: 0.0,
    sectorCode: 'INTL',
    openDate: '20150101',
    branchCode: 'HQ0001',
  },
];

export const DEMO_TRANSACTIONS: TransactionSubmission[] = [
  {
    sequenceNum: 1001,
    date: '20261231',
    time: '090512',
    type: 'DEP',
    sourceAccount: 'ACCT00000001',
    amount: 250000.0,
    currency: 'USD',
    description: 'FEDWIRE INCOMING SETTLEMENT',
    operatorId: 'OP001',
    branchCode: 'NYC001',
    batchId: 1,
  },
  {
    sequenceNum: 1002,
    date: '20261231',
    time: '091840',
    type: 'XFR',
    sourceAccount: 'ACCT00000001',
    targetAccount: 'ACCT00000002',
    amount: 125000.0,
    currency: 'USD',
    description: 'TREASURY LIQUIDITY SWEEP',
    operatorId: 'OP001',
    branchCode: 'NYC001',
    batchId: 1,
  },
  {
    sequenceNum: 1003,
    date: '20261231',
    time: '100215',
    type: 'WDR',
    sourceAccount: 'ACCT00000003',
    amount: 18500.0,
    currency: 'USD',
    description: 'VENDOR ACH DISBURSEMENT',
    operatorId: 'OP002',
    branchCode: 'CHI003',
    batchId: 1,
  },
  {
    sequenceNum: 1004,
    date: '20261231',
    time: '103000',
    type: 'FEE',
    sourceAccount: 'ACCT00000003',
    amount: 50000.0,
    currency: 'USD',
    description: 'QUARTERLY CUSTODY FEE',
    operatorId: 'SYSFEE',
    branchCode: 'CHI003',
    batchId: 1,
  },
  {
    sequenceNum: 1005,
    date: '20261231',
    time: '110000',
    type: 'INT',
    sourceAccount: 'ACCT00000004',
    amount: 1.0,
    currency: 'USD',
    description: 'DAILY INTEREST ACCRUAL',
    operatorId: 'SYSINT',
    branchCode: 'BOS004',
    batchId: 1,
  },
  {
    sequenceNum: 1006,
    date: '20261231',
    time: '111522',
    type: 'WDR',
    sourceAccount: 'ACCT00000003',
    amount: 95000.0,
    currency: 'USD',
    description: 'OVERDRAFT LIMIT BREACH TEST',
    operatorId: 'OP002',
    branchCode: 'CHI003',
    batchId: 1,
  },
  {
    sequenceNum: 1007,
    date: '20261231',
    time: '113000',
    type: 'DEP',
    sourceAccount: 'ACCT00000005',
    amount: 2500.0,
    currency: 'USD',
    description: 'FROZEN ACCOUNT REJECTION TEST',
    operatorId: 'OP003',
    branchCode: 'SEA005',
    batchId: 1,
  },
  {
    sequenceNum: 1001,
    date: '20261231',
    time: '114500',
    type: 'DEP',
    sourceAccount: 'ACCT00000001',
    amount: 250000.0,
    currency: 'USD',
    description: 'DUPLICATE SEQUENCE E06 TEST',
    operatorId: 'OP001',
    branchCode: 'NYC001',
    batchId: 1,
  },
];
