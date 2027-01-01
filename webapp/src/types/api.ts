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
  postingDate: string;
  txnSequence: number;
  txnType: string;
  debitAccount: string;
  creditAccount: string;
  amount: number;
  currency: string;
  description: string;
  batchId: number;
  status: string;
}

export interface ErrorEntity {
  id: number;
  batchRunId: string;
  sourceProgram: string;
  errorCode: string;
  severity: string;
  txnSequence: number;
  txnType: string;
  accountNum: string;
  amount: number;
  message: string;
  timestamp: string;
  reprocessFlag: string;
}

export interface ExceptionEntity {
  id: number;
  batchRunId: string;
  exceptionType: string;
  severity: string;
  accountNum: string;
  expectedValue: number;
  actualValue: number;
  variance: number;
  description: string;
}

export interface AuditEntity {
  id: number;
  batchRunId: string;
  stage: string;
  sequenceNum: number;
  timestamp: string;
  programId: string;
  actionCode: string;
  txnSequence: number;
  accountNum: string;
  amount: number;
  status: string;
  operatorId: string;
  detail: string;
  prevHash: string;
  currHash: string;
  hmacSignature: string | null;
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
