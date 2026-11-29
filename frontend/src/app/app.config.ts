import { APP_INITIALIZER, ApplicationConfig, LOCALE_ID, provideZoneChangeDetection } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { routes } from './app.routes';
import { ConfigService } from './core/config.service';
import { AuthService } from './core/auth.service';
import { SessionService } from './core/session.service';
import { authInterceptor } from './core/auth.interceptor';

registerLocaleData(localeFr);

function demarrer(cfg: ConfigService, auth: AuthService, session: SessionService) {
  return async () => {
    await cfg.charger();
    await auth.initialiser();
    if (auth.connecte()) await session.charger();
  };
}

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withInterceptors([authInterceptor])),
    { provide: LOCALE_ID, useValue: 'fr' },
    { provide: APP_INITIALIZER, useFactory: demarrer, deps: [ConfigService, AuthService, SessionService], multi: true },
  ]
};
