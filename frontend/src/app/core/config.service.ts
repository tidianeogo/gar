import { Injectable } from '@angular/core';

export interface ConfigSeap {
  apiUrl: string;
  keycloakUrl: string;
  platformRealm: string;
  clientId: string;
  organisationParDefaut?: string;
}

/** Configuration lue au démarrage (public/config.json), modifiable sans recompiler. */
@Injectable({ providedIn: 'root' })
export class ConfigService {
  config!: ConfigSeap;

  async charger(): Promise<void> {
    const r = await fetch('config.json', { cache: 'no-store' });
    this.config = await r.json();
  }

  get api(): string { return this.config.apiUrl.replace(/\/$/, ''); }
}
