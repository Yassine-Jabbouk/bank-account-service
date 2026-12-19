import { bootstrapApplication } from '@angular/platform-browser';
import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { appConfig } from './app/app.config';
import { App } from './app/app';
import { keycloak } from './app/core/auth';

registerLocaleData(localeFr);

// OpenID Connect login (authorization code + PKCE) with Keycloak before starting the application
keycloak
  .init({ onLoad: 'login-required', pkceMethod: 'S256', checkLoginIframe: false })
  .then(() => bootstrapApplication(App, appConfig))
  .catch((err) => {
    console.error(err);
    document.body.innerHTML =
      '<div style="padding:2rem;font-family:sans-serif">Impossible de joindre Keycloak (http://localhost:8080). ' +
      'Lancez <code>docker compose up -d</code> puis rechargez la page.</div>';
  });
