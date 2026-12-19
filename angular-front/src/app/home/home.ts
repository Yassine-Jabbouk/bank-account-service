import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth';

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="container py-5">
      <h2>Bonjour {{ auth.fullName }}</h2>
      <p class="text-muted">Connecté en tant que <strong>{{ auth.username }}</strong>
        ({{ auth.isAdvisor ? 'conseiller' : auth.isClient ? 'client' : 'sans rôle' }}).</p>
      <div class="row g-3 mt-2">
        @if (auth.isClient) {
          <div class="col-md-4"><a class="card card-body text-decoration-none h-100" routerLink="/credits/new">
            <h5><i class="bi bi-cash-coin"></i> Demander un crédit</h5><span class="text-muted">Montant, durée, confirmation.</span></a></div>
          <div class="col-md-4"><a class="card card-body text-decoration-none h-100" routerLink="/credits/mine">
            <h5><i class="bi bi-folder2-open"></i> Mes demandes</h5><span class="text-muted">Suivi et association Telegram.</span></a></div>
        }
        @if (auth.isAdvisor) {
          <div class="col-md-4"><a class="card card-body text-decoration-none h-100" routerLink="/advisor/requests">
            <h5><i class="bi bi-inboxes"></i> Traiter les demandes</h5><span class="text-muted">Accepter ou refuser avec motif.</span></a></div>
          <div class="col-md-4"><a class="card card-body text-decoration-none h-100" routerLink="/advisor/dashboard">
            <h5><i class="bi bi-speedometer2"></i> Tableau de bord crédits</h5><span class="text-muted">Statuts et délai moyen.</span></a></div>
          <div class="col-md-4"><a class="card card-body text-decoration-none h-100" routerLink="/advisor/operations">
            <h5><i class="bi bi-activity"></i> Opérations en temps réel</h5><span class="text-muted">Kafka Streams.</span></a></div>
        }
      </div>
    </div>`,
})
export class Home {
  auth = inject(AuthService);
}
