import { HttpErrorResponse } from '@angular/common/http';

/** Extracts a readable message from a ProblemDetail / HTTP error. */
export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return 'Service injoignable. Vérifiez que la gateway et le microservice sont démarrés.';
    if (err.status === 401) return 'Session expirée, reconnectez-vous.';
    if (err.status === 403) return err.error?.detail ?? 'Accès refusé.';
    return err.error?.detail ?? err.error?.message ?? `Erreur ${err.status}`;
  }
  return String(err);
}
