import { Component, computed, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe, SlicePipe } from '@angular/common';
import { Subscription } from 'rxjs';
import { AnalyticsApi } from '../services/analytics-api';
import { AccountStats } from '../model/analytics.model';
import { errorMessage } from '../core/errors';

/** Advisor: real-time indicators of bank operations computed by Kafka Streams, pushed by SSE. */
@Component({
  selector: 'app-operations-dashboard',
  standalone: true,
  imports: [DatePipe, DecimalPipe, SlicePipe],
  templateUrl: './operations-dashboard.html',
})
export class OperationsDashboard implements OnInit, OnDestroy {
  private api = inject(AnalyticsApi);
  private subscription?: Subscription;

  totals = signal<Map<string, AccountStats>>(new Map());
  windows = signal<Map<string, AccountStats>>(new Map());
  flash = signal<string | null>(null);
  live = signal(false);
  lastUpdate = signal<Date | null>(null);
  windowSize = signal<number | null>(null);
  error = signal<string | null>(null);
  simulating = signal(false);

  accounts = computed(() => [...this.totals().values()].sort((a, b) => b.operationsCount - a.operationsCount));
  periods = computed(() =>
    [...this.windows().values()]
      .sort((a, b) => (b.windowStart ?? '').localeCompare(a.windowStart ?? '') || a.accountId.localeCompare(b.accountId))
      .slice(0, 30),
  );
  global = computed(() => {
    const all = [...this.totals().values()];
    return {
      count: all.reduce((s, a) => s + a.operationsCount, 0),
      debit: all.reduce((s, a) => s + a.totalDebit, 0),
      credit: all.reduce((s, a) => s + a.totalCredit, 0),
      accounts: all.length,
    };
  });

  ngOnInit() {
    this.api.info().subscribe({ next: (i) => this.windowSize.set(i.windowSizeSeconds) });
    this.api.totals().subscribe({
      next: (list) => this.totals.set(new Map(list.map((s) => [s.accountId, s]))),
      error: (e) => this.error.set(errorMessage(e)),
    });
    this.api.periods(60).subscribe({
      next: (list) => this.windows.set(new Map(list.map((s) => [windowKey(s), s]))),
    });
    this.subscription = this.api.stream().subscribe((update) => {
      this.live.set(true);
      this.lastUpdate.set(new Date());
      if (update.kind === 'TOTAL') {
        this.totals.update((m) => new Map(m).set(update.stats.accountId, update.stats));
        this.flash.set(update.stats.accountId);
      } else {
        this.windows.update((m) => new Map(m).set(windowKey(update.stats), update.stats));
      }
    });
  }

  ngOnDestroy() {
    this.subscription?.unsubscribe();
  }

  simulate() {
    this.simulating.set(true);
    this.api.simulateOperations(20).subscribe({
      next: () => this.simulating.set(false),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.simulating.set(false);
      },
    });
  }
}

function windowKey(s: AccountStats): string {
  return `${s.accountId}@${s.windowStart}`;
}
