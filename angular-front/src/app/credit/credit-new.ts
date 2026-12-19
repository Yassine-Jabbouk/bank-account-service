import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { CreditApi } from '../services/credit-api';
import { CreditRequest } from '../model/credit.model';
import { errorMessage } from '../core/errors';

/** Client: amount + duration form, explicit confirmation, then the reference of the request. */
@Component({
  selector: 'app-credit-new',
  standalone: true,
  imports: [FormsModule, DecimalPipe, RouterLink],
  templateUrl: './credit-new.html',
})
export class CreditNew {
  private api = inject(CreditApi);

  amount: number | null = null;
  durationMonths: number | null = null;
  step = signal<'form' | 'confirm' | 'done'>('form');
  sending = signal(false);
  error = signal<string | null>(null);
  created = signal<CreditRequest | null>(null);

  get monthlyEstimate(): number | null {
    if (!this.amount || !this.durationMonths) return null;
    const r = 0.05 / 12; // indicative 5 % yearly rate, for display only
    return (this.amount * r) / (1 - Math.pow(1 + r, -this.durationMonths));
  }

  review() {
    this.error.set(null);
    this.step.set('confirm');
  }

  back() {
    this.step.set('form');
  }

  confirm() {
    if (!this.amount || !this.durationMonths) return;
    this.sending.set(true);
    this.error.set(null);
    this.api.submit(this.amount, this.durationMonths).subscribe({
      next: (req) => {
        this.created.set(req);
        this.step.set('done');
        this.sending.set(false);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.step.set('form');
        this.sending.set(false);
      },
    });
  }

  reset() {
    this.amount = null;
    this.durationMonths = null;
    this.created.set(null);
    this.step.set('form');
  }
}
