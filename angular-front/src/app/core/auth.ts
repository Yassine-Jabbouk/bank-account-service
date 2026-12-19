import { Injectable } from '@angular/core';
import Keycloak from 'keycloak-js';
import { KEYCLOAK_CONFIG } from './config';

/** Single Keycloak (OpenID Connect) instance, initialised in main.ts before Angular starts. */
export const keycloak = new Keycloak(KEYCLOAK_CONFIG);

export type Role = 'CLIENT' | 'CONSEILLER';

@Injectable({ providedIn: 'root' })
export class AuthService {
  get username(): string {
    return keycloak.tokenParsed?.['preferred_username'] ?? '';
  }

  get fullName(): string {
    return keycloak.tokenParsed?.['name'] ?? this.username;
  }

  hasRole(role: Role): boolean {
    return keycloak.hasRealmRole(role);
  }

  get isClient(): boolean {
    return this.hasRole('CLIENT');
  }

  get isAdvisor(): boolean {
    return this.hasRole('CONSEILLER');
  }

  /** Returns a valid access token, refreshing it when it expires in less than 30 s. */
  async token(): Promise<string | undefined> {
    try {
      await keycloak.updateToken(30);
    } catch {
      await keycloak.login();
    }
    return keycloak.token;
  }

  logout(): Promise<void> {
    return keycloak.logout({ redirectUri: window.location.origin });
  }

  account(): Promise<void> {
    return keycloak.accountManagement();
  }
}
