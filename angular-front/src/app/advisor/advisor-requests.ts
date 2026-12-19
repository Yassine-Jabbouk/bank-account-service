import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe, DecimalPipe } from '@angular/common';
import { CreditApi } from '../services/credit-api';
import { CHANNEL_LABEL, CreditRequest, CreditStatus, STATUS_BADGE, STATUS_LABEL } from '../model/credit.model';
import { errorMessage } from '../core/errors';

/** Advisor: all requests (both channels), filters, and accept / refuse with a reason. */
@Component({
  selector: 'app-advisor-requests',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './advisor-requests.html',
})
export class AdvisorRequests implements OnInit {
  private api = inject(CreditApi);
  readonly STATUS_LABEL = STATUS_LABEL;
  readonly STATUS_BADGE = STATUS_BADGE;
  readonly CHANNEL_LABEL = CHANNEL_LABEL;

  from = '';
  to = '';
  status: CreditStatus | '' = 'PENDING';
  requests = signal<CreditRequest[]>([]);
  error = signal<string | null>(null);
  info = signal<string | null>(null);

  selected = signal<CreditRequest | null>(null);
  reason = '';
  deciding = signal(false);

  ngOnInit() {
    this.load();
  }

  load() {
    this.api.search(this.from, this.to, this.status).subscribe({
      next: (r) => {
        this.requests.set(r);
        this.error.set(null);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  open(r: CreditRequest) {
    this.selected.set(r);
    this.reason = '';
    this.info.set(null);
  }

  close() {
    this.selected.set(null);
  }

  decide(decision: 'ACCEPT' | 'REJECT') {
    const r = this.selected();
    if (!r || !this.reason.trim()) return;
    this.deciding.set(true);
    this.api.decide(r.reference, decision, this.reason.trim()).subscribe({
      next: (updated) => {
        this.info.set(`Demande ${updated.reference} : ${STATUS_LABEL[updated.status]}.`);
        this.deciding.set(false);
        this.selected.set(null);
        this.load();
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.deciding.set(false);
        this.load();
      },
    });
  }
}
