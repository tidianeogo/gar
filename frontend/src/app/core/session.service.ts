import { Injectable, computed, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ApiService } from './api.service';
import { Moi, Periode } from './modeles';

/** Profil de l'utilisateur connecté et période sélectionnée, partagés par tous les écrans. */
@Injectable({ providedIn: 'root' })
export class SessionService {
  readonly moi = signal<Moi | null>(null);
  readonly periodeId = signal<string | null>(null);
  readonly erreur = signal<string | null>(null);

  readonly periodes = computed<Periode[]>(() => this.moi()?.periodes ?? []);
  readonly periode = computed(() => this.periodes().find(p => p.id === this.periodeId()) ?? null);
  readonly modules = computed(() => new Set(this.moi()?.modules ?? []));
  readonly roles = computed(() => new Set((this.moi()?.affectations ?? []).map(a => a.role)));
  readonly devise = computed(() => this.moi()?.organisation?.devise ?? 'XOF');

  constructor(private api: ApiService) {}

  async charger(): Promise<void> {
    try {
      const m = await firstValueFrom(this.api.moi());
      this.moi.set(m);
      if (!this.periodeId()) this.periodeId.set(m.periodeCourante ?? null);
    } catch (e) {
      this.erreur.set('Impossible de charger votre profil : le serveur SEAP est-il démarré ?');
    }
  }

  aModule(m: string) { return this.modules().has(m); }
  aRole(...r: string[]) { return r.some(x => this.roles().has(x)); }
  niveau(rang: number) { return this.moi()?.niveaux?.find(n => n.rang === rang); }
}
