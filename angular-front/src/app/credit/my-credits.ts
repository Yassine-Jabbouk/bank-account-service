import { Component, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { CreditApi } from '../services/credit-api';
import {
  CHANNEL_LABEL, CreditRequest, STATUS_BADGE, STATUS_LABEL, TelegramLinkCode, TelegramLinkStatus,
} from '../model/credit.model';
import { errorMessage } from '../core/errors';

/** Client space: own requests (both channels) and Telegram association. */
@Component({
  selector: 'app-my-credits',
  standalone: true,
  imports: [DatePipe, DecimalPipe, RouterLink],
  templateUrl: './my-credits.html',
})
export class MyCredits implements OnInit, OnDestroy {
  private api = inject(CreditApi);
  readonly STATUS_LABEL = STATUS_LABEL;
  readonly STATUS_BADGE = STATUS_BADGE;
  readonly CHANNEL_LABEL = CHANNEL_LABEL;

  requests = signal<CreditRequest[]>([]);
  error = signal<string | null>(null);
  link = signal<TelegramLinkStatus | null>(null);
  code = signal<TelegramLinkCode | null>(null);
  private timer?: ReturnType<typeof setInterval>;

  ngOnInit() {
    this.load();
    this.loadLink();
    // keep statuses fresh (advisor decision, Telegram request, link done in Telegram)
    this.timer = setInterval(() => {
      this.load();
      if (this.code()) this.loadLink();
    }, 5000);
  }

  ngOnDestroy() {
    clearInterval(this.timer);
  }

  load() {
    this.api.mine().subscribe({
      next: (r) => {
        this.requests.set(r);
        this.error.set(null);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  loadLink() {
    this.api.linkStatus().subscribe({
      next: (s) => {
        this.link.set(s);
        if (s.linked) this.code.set(null);
      },
    });
  }

  generateCode() {
    this.api.newLinkCode().subscribe({
      next: (c) => this.code.set(c),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  unlink() {
    this.api.unlink().subscribe(() => this.loadLink());
  }
}
