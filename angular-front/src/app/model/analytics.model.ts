export interface AccountStats {
  accountId: string;
  operationsCount: number;
  debitCount: number;
  creditCount: number;
  totalDebit: number;
  totalCredit: number;
  lastOperationAt: string;
  windowStart?: string;
  windowEnd?: string;
}

export interface StatsUpdate {
  kind: 'TOTAL' | 'WINDOW';
  stats: AccountStats;
}
