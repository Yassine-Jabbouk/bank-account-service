import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API } from '../core/config';
import { AuthService } from '../core/auth';
import { AccountStats, StatsUpdate } from '../model/analytics.model';

@Injectable({ providedIn: 'root' })
export class AnalyticsApi {
  private http = inject(HttpClient);
  private auth = inject(AuthService);

  totals() {
    return this.http.get<AccountStats[]>(`${API.analytics}/accounts`);
  }

  periods(minutes = 60) {
    return this.http.get<AccountStats[]>(`${API.analytics}/periods`, { params: { minutes } });
  }

  info() {
    return this.http.get<{ streamState: string; windowSizeSeconds: number }>(`${API.analytics}/info`);
  }

  simulateOperations(count = 20) {
    return this.http.post<unknown[]>(`${API.ebank}/operations/simulate`, null, { params: { count } });
  }

  /**
   * Server-sent events pushed by Kafka Streams. EventSource cannot send an Authorization header,
   * so the stream is read with fetch(). Reconnects automatically.
   */
  stream(): Observable<StatsUpdate> {
    return new Observable<StatsUpdate>((subscriber) => {
      const controller = new AbortController();
      let stopped = false;

      const connect = async () => {
        while (!stopped) {
          try {
            const token = await this.auth.token();
            const response = await fetch(`${API.analytics}/stream`, {
              headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
              signal: controller.signal,
            });
            if (!response.ok || !response.body) throw new Error(`HTTP ${response.status}`);
            const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
            let buffer = '';
            for (;;) {
              const { value, done } = await reader.read();
              if (done) break;
              buffer += value.replace(/\r/g, '');
              let index: number;
              while ((index = buffer.indexOf('\n\n')) >= 0) {
                const block = buffer.slice(0, index);
                buffer = buffer.slice(index + 2);
                const event = block.split('\n').find((l) => l.startsWith('event:'))?.slice(6).trim();
                const data = block.split('\n').filter((l) => l.startsWith('data:')).map((l) => l.slice(5)).join('\n');
                if (event === 'stats' && data) subscriber.next(JSON.parse(data) as StatsUpdate);
              }
            }
          } catch (e) {
            if (stopped) return;
            console.warn('Analytics stream interrupted, reconnecting', e);
          }
          await new Promise((r) => setTimeout(r, 3000));
        }
      };
      connect();
      return () => {
        stopped = true;
        controller.abort();
      };
    });
  }
}
