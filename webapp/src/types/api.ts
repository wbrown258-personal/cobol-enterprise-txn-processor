export type NavSection =
  | 'pipeline'
  | 'accounts'
  | 'transactions'
  | 'journal'
  | 'errors'
  | 'audit'
  | 'reports';

export interface BatchRun {
  batchRunId: string;
  runDate: string;
  runTime: string;
  status: 'CREATED' | 'RUNNING' | 'SUCCESS' | 'WARNING' | 'ABORTED' | 'FAILED' | string;
  finalRc: number;
  abortedAtStep: string | null;
  stepResultsJson: string | null;
  reportsJson?: string | null;
  createdAt: string;
  completedAt: string | null;
}

export interface StepSummary {
  programId: string;
  stepName: string;
  returnCode: number;
  metrics: Record<string, number | string>;
}

export interface PipelineExecutionResult {
  batchRunId: string;
  runDate: string;
  runTime: string;
  status: string;
  finalReturnCode: number;
  abortedAtStep: string | null;
  steps: StepSummary[];
  reports: Record<string, string>;
}

export interface AccountEntity {
  id: number;
  batchRunId: string;
  lineOrder: number;
  accountNum: string;
  accountName: string;
  accountType: string;
  tier: string;
  status: string;
  currency: string;
  openingBalance: number;
  currentBalance: number;
  dailyDebits: number;
  dailyCredits: number;
  dailyTxnCount: number;
  dailyXfrUsed: number;
  dailyXfrLimit: number;
  overdraftLimit: number;
  riskWeight: number;
  sectorCode: string;
  openDate: string;
  lastActivityDate: string;
  branchCode: string;
}

export interface TransactionEntity {
  id: number;
  batchRunId: string;
  lineOrder: number;
  sequenceNum: number;
  txnDate: string;
  txnTime: string;
  type: string;
  sourceAccount: string;
  targetAccount: string;
  amount: number;
  originalAmount: number;
  currency: string;
  description: string;
  operatorId: string;
  branchCode: string;
  reasonCode: string;
  status: string;
  errorCode: string;
  batchId: number;
}

export interface JournalEntryEntity {
  id: number;
  batchRunId: string;
  entryNum: number;
  postingNum: number | null;
  date: string;
  time: string;
  txnSequence: number;
  entryType: string;
  debitAccount: string;
  creditAccount: string;
  amount: number;
  description: string;
  programId: string;
  status: string;
}

export interface ErrorEntity {
  id: number;
  batchRunId: string;
  sequenceNum: number;
  txnSequence: number;
  date: string;
  time: string;
  code: string;
  severity: string;
  programId: string;
  description: string;
  sourceAccount: string;
  targetAccount: string;
  amount: number;
  originalType: string;
  reprocessFlag: string;
}

export interface ExceptionEntity {
  id: number;
  batchRunId: string;
  accountNum: string;
  exceptionType: string;
  severity: string;
  description: string;
  observedValue: number;
  thresholdValue: number;
}

export interface AuditEntity {
  id: number;
  batchRunId: string;
  stage: string;
  sequenceNum: number;
  date: string;
  time: string;
  programId: string;
  actionCode: string;
  txnSequence: number;
  accountNum: string;
  amount: number;
  beforeBalance: number;
  afterBalance: number;
  operatorId: string;
  description: string;
  prevHash: string;
  currHash: string;
  chainStatus: string;
  hmacHash: string | null;
}

export interface AccountSubmission {
  accountNum: string;
  accountName: string;
  accountType: string;
  tier: string;
  status: string;
  currency: string;
  openingBalance: number;
  dailyXfrLimit?: number;
  overdraftLimit?: number;
  riskWeight?: number;
  sectorCode?: string;
  openDate?: string;
  branchCode?: string;
}

export interface TransactionSubmission {
  sequenceNum: number;
  date: string;
  time: string;
  type: string;
  sourceAccount: string;
  targetAccount?: string;
  amount: number;
  currency: string;
  description?: string;
  operatorId?: string;
  branchCode?: string;
  reasonCode?: string;
  batchId: number;
}
