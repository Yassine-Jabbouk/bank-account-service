import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { API } from '../core/config';
import {
  CreditRequest, CreditStats, CreditStatus, TelegramLinkCode, TelegramLinkStatus,
} from '../model/credit.model';

@Injectable({ providedIn: 'root' })
export class CreditApi {
  private http = inject(HttpClient);
  private base = `${API.credit}/credit-requests`;

  // --- client ---
  submit(amount: number, durationMonths: number) {
    return this.http.post<CreditRequest>(this.base, { amount, durationMonths });
  }

  mine() {
    return this.http.get<CreditRequest[]>(`${this.base}/mine`);
  }

  linkStatus() {
    return this.http.get<TelegramLinkStatus>(`${API.credit}/telegram/link`);
  }

  newLinkCode() {
    return this.http.post<TelegramLinkCode>(`${API.credit}/telegram/link-code`, {});
  }

  unlink() {
    return this.http.delete<void>(`${API.credit}/telegram/link`);
  }

  // --- advisor ---
  search(from?: string, to?: string, status?: CreditStatus | '') {
    return this.http.get<CreditRequest[]>(this.base, { params: params({ from, to, status }) });
  }

  decide(reference: string, decision: 'ACCEPT' | 'REJECT', reason: string) {
    return this.http.put<CreditRequest>(`${this.base}/${reference}/decision`, { decision, reason });
  }

  stats(from?: string, to?: string) {
    return this.http.get<CreditStats>(`${this.base}/stats`, { params: params({ from, to }) });
  }
}

function params(values: Record<string, string | undefined | null>): HttpParams {
  let p = new HttpParams();
  for (const [k, v] of Object.entries(values)) if (v) p = p.set(k, v);
  return p;
}
