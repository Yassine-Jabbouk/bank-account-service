export type CreditStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED';
export type Channel = 'WEB' | 'TELEGRAM';

export interface CreditRequest {
  reference: string;
  clientUsername: string;
  clientFullName: string;
  amount: number;
  durationMonths: number;
  status: CreditStatus;
  channel: Channel;
  createdAt: string;
  decidedAt?: string;
  decidedBy?: string;
  decisionReason?: string;
}

export interface CreditStats {
  from: string;
  to: string;
  total: number;
  pending: number;
  accepted: number;
  rejected: number;
  averageDecisionDelaySeconds: number | null;
  byChannel: Record<Channel, number>;
}

export interface TelegramLinkCode {
  code: string;
  expiresAt: string;
  command: string;
}

export interface TelegramLinkStatus {
  linked: boolean;
  linkedAt?: string;
}

export const STATUS_LABEL: Record<CreditStatus, string> = {
  PENDING: 'En attente',
  ACCEPTED: 'Acceptée',
  REJECTED: 'Refusée',
};

export const STATUS_BADGE: Record<CreditStatus, string> = {
  PENDING: 'text-bg-warning',
  ACCEPTED: 'text-bg-success',
  REJECTED: 'text-bg-danger',
};

export const CHANNEL_LABEL: Record<Channel, string> = {
  WEB: 'Web',
  TELEGRAM: 'Telegram',
};

/** "2 j 3 h", "4 h 12 min", "35 s"... */
export function formatDuration(seconds: number | null | undefined): string {
  if (seconds == null) return '—';
  const s = Math.round(seconds);
  const d = Math.floor(s / 86400), h = Math.floor((s % 86400) / 3600), m = Math.floor((s % 3600) / 60);
  if (d > 0) return `${d} j ${h} h`;
  if (h > 0) return `${h} h ${m} min`;
  if (m > 0) return `${m} min ${s % 60} s`;
  return `${s} s`;
}
