import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';
import { SessionService } from './session.service';

export const connecte: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.connecte() ? true : inject(Router).parseUrl('/connexion');
};

/** Accès à un module d'administration selon les rôles de realm Keycloak. */
export const module = (...modules: string[]): CanActivateFn => () => {
  const s = inject(SessionService);
  return modules.some(m => s.aModule(m)) ? true : inject(Router).parseUrl('/');
};

/** Les comptes de la plateforme n'ont pas accès au portail métier. */
export const portail: CanActivateFn = () => {
  const s = inject(SessionService);
  return s.moi()?.plateforme ? inject(Router).parseUrl('/plateforme') : true;
};
