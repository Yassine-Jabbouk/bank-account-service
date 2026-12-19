import { Component, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { CreditApi } from '../services/credit-api';
import { CreditStats, formatDuration } from '../model/credit.model';
import { errorMessage } from '../core/errors';

/** Advisor dashboard: pending / accepted / refused counts and mean decision delay, filtered by submission period. */
@Component({
  selector: 'app-credit-dashboard',
  standalone: true,
  imports: [FormsModule, DatePipe],
  templateUrl: './credit-dashboard.html',
})
export class CreditDashboard implements OnInit, OnDestroy {
  private api = inject(CreditApi);
  readonly formatDuration = formatDuration;

  from = '';
  to = '';
  stats = signal<CreditStats | null>(null);
  error = signal<string | null>(null);
  updatedAt = signal<Date | null>(null);
  private timer?: ReturnType<typeof setInterval>;

  ngOnInit() {
    this.load();
    this.timer = setInterval(() => this.load(), 10000);
  }

  ngOnDestroy() {
    clearInterval(this.timer);
  }

  load() {
    this.api.stats(this.from, this.to).subscribe({
      next: (s) => {
        this.stats.set(s);
        this.error.set(null);
        this.updatedAt.set(new Date());
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  clear() {
    this.from = '';
    this.to = '';
    this.load();
  }

  percent(value: number): number {
    const total = this.stats()?.total ?? 0;
    return total ? Math.round((value / total) * 100) : 0;
  }
}
