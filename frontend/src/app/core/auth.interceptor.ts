import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';
import { AuthService } from './auth.service';
import { ConfigService } from './config.service';

/** Ajoute le jeton Keycloak (rafraîchi au besoin) aux appels de l'API SEAP. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const cfg = inject(ConfigService);
  const auth = inject(AuthService);
  if (!req.url.startsWith(cfg.api) || req.url.includes('/api/public/')) return next(req);
  return from(auth.jeton()).pipe(
    switchMap(t => next(t ? req.clone({ setHeaders: { Authorization: `Bearer ${t}` } }) : req))
  );
};
