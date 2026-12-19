import { ApplicationConfig, LOCALE_ID } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { routes } from './app.routes';
import { provideMarkdown } from 'ngx-markdown';
import { loadingInterceptorInterceptor } from './interceptors/loading-interceptor-interceptor';
import { authInterceptor } from './core/auth-interceptor';

export const appConfig: ApplicationConfig = {
  providers: [
    provideRouter(routes),
    provideHttpClient(withInterceptors([authInterceptor, loadingInterceptorInterceptor])),
    provideMarkdown(),
    { provide: LOCALE_ID, useValue: 'fr-FR' },
  ],
};
