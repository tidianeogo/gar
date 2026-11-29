import { Injectable, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { ConfigService } from './config.service';

const CLE_REALM = 'seap.realm';

/**
 * Authentification déléguée à Keycloak : un realm par organisation, un realm « plateforme »
 * pour les super-administrateurs. Le realm est choisi sur la page de connexion puis mémorisé.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private kc?: Keycloak;
  readonly connecte = signal(false);

  constructor(private cfg: ConfigService) {}

  get realm(): string | null {
    try { return localStorage.getItem(CLE_REALM); } catch { return null; }
  }

  async initialiser(): Promise<void> {
    const realm = this.realm;
    if (!realm) return;
    this.kc = new Keycloak({ url: this.cfg.config.keycloakUrl, realm, clientId: this.cfg.config.clientId });
    try {
      const ok = await this.kc.init({ onLoad: 'login-required', pkceMethod: 'S256', checkLoginIframe: false });
      this.connecte.set(ok);
    } catch (e) {
      console.error('Keycloak indisponible', e);
      this.oublierRealm();
    }
  }

  /** Choisit l'organisation (realm) puis redirige vers la page de connexion Keycloak. */
  seConnecter(realm: string): void {
    try { localStorage.setItem(CLE_REALM, realm); } catch { /* navigation privée */ }
    window.location.href = '/';
  }

  async jeton(): Promise<string | undefined> {
    if (!this.kc) return undefined;
    try { await this.kc.updateToken(30); } catch { await this.kc.login(); }
    return this.kc.token;
  }

  get nom(): string {
    const p = this.kc?.tokenParsed as Record<string, unknown> | undefined;
    return (p?.['name'] as string) || (p?.['preferred_username'] as string) || '';
  }

  compte(): void { this.kc?.accountManagement(); }

  deconnecter(): void {
    const kc = this.kc;
    this.oublierRealm();
    kc?.logout({ redirectUri: window.location.origin + '/' });
  }

  private oublierRealm(): void {
    try { localStorage.removeItem(CLE_REALM); } catch { /* ignore */ }
    this.connecte.set(false);
  }
}
