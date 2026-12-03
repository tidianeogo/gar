import { Component, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../core/auth.service';
import { SessionService } from '../core/session.service';
import { LogoComponent } from '../shared/logo.component';
import { LibellePipe } from '../shared/format.pipes';

interface Lien { route: string; libelle: string; exact?: boolean; }
interface Groupe { num: string; titre: string; liens: Lien[]; }

/** Pages d'où l'on ouvre la fiche d'un nœud : elles restent surlignées pendant la consultation de la fiche. */
const ORIGINES_NOEUD = ['/', '/arbre', '/contribution', '/alertes', '/gouvernance', '/correlation', '/validations'];

@Component({
  selector: 'gar-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, FormsModule, LogoComponent, LibellePipe],
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.scss'
})
export class ShellComponent {
  auth = inject(AuthService);
  session = inject(SessionService);
  menuOuvert = signal(false);
  navOuverte = signal(false);
  private router = inject(Router);
  private url = toSignal(this.router.events.pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd), map(e => e.urlAfterRedirects)),
    { initialValue: this.router.url });
  private dernierActif: string | null = null;

  /**
   * Entrée du menu à surligner. On retient l'entrée dont l'URL correspond le mieux ; pour une page sans entrée propre
   * (fiche d'un nœud ouverte depuis le tableau de bord, les alertes…), on garde l'entrée d'où l'on vient, sinon « Arbre ».
   */
  actif = computed(() => {
    const chemin = this.url().split(/[?#]/)[0] || '/';
    if (chemin.startsWith('/noeud/')) {
      if (!this.dernierActif || !ORIGINES_NOEUD.includes(this.dernierActif)) this.dernierActif = '/arbre';
      return this.dernierActif;
    }
    let meilleur: string | null = null;
    for (const l of this.groupes().flatMap(g => g.liens)) {
      const ok = l.exact ? chemin === l.route : (chemin === l.route || chemin.startsWith(l.route + '/'));
      if (ok && (!meilleur || l.route.length > meilleur.length)) meilleur = l.route;
    }
    if (meilleur) this.dernierActif = meilleur;
    return meilleur ?? this.dernierActif;
  });

  groupes = computed<Groupe[]>(() => {
    const s = this.session;
    const m = s.moi();
    if (!m) return [];
    if (m.plateforme) return [{ num: '01', titre: 'Plateforme', liens: [{ route: '/plateforme', libelle: 'Organisations et supervision' }] }];
    const g: Groupe[] = [];
    const roles = s.roles();
    if (roles.size > 0) {
      const pilotage: Lien[] = [
        { route: '/', libelle: 'Tableau de bord', exact: true },
        { route: '/arbre', libelle: 'Arbre des résultats' },
        { route: '/contribution', libelle: 'Ma contribution' },
        { route: '/alertes', libelle: 'Alertes' },
        { route: '/gouvernance', libelle: 'Gouvernance et livrables' },
      ];
      if (s.aRole('CG', 'CPROG', 'RPROG', 'RACTION')) pilotage.push({ route: '/correlation', libelle: 'Corrélation APP / TCB' });
      g.push({ num: '01', titre: 'Pilotage', liens: pilotage });
      g.push({ num: '02', titre: 'Cadre de performance', liens: [
        { route: '/performance', libelle: 'Tableau de bord de la performance', exact: true },
        { route: '/performance/referentiel', libelle: 'Référentiels du CMR' },
        { route: '/performance/cmr', libelle: 'CMR du ministère' },
        { route: '/performance/suivi', libelle: 'Suivi de la performance' },
      ] });
      const saisie: Lien[] = [];
      if (s.aRole('AGENT_PHYSIQUE', 'AGENT_FINANCIER')) saisie.push({ route: '/saisies', libelle: 'Mes saisies' });
      if (s.aRole('RACTIVITE', 'RACTION', 'RPROG', 'CPROG')) saisie.push({ route: '/validations', libelle: 'À valider' });
      if (saisie.length) g.push({ num: String(g.length + 1).padStart(2, '0'), titre: 'Saisie et validation', liens: saisie });
    }
    const admin: Lien[] = [];
    if (s.aModule('ADMIN_ACCES')) admin.push({ route: '/admin/acces', libelle: 'Comptes et habilitations' });
    if (s.aModule('ADMIN_FONCTIONNEL')) admin.push({ route: '/admin/parametrage', libelle: 'Paramétrage' });
    if (s.aModule('AUDITEUR') || s.aModule('ADMIN_ACCES') || s.aModule('ADMIN_FONCTIONNEL')) admin.push({ route: '/admin/audit', libelle: "Journal d'audit" });
    if (admin.length) g.push({ num: String(g.length + 1).padStart(2, '0'), titre: 'Administration', liens: admin });
    return g;
  });

  sansRole = computed(() => {
    const m = this.session.moi();
    return !!m && !m.plateforme && this.session.roles().size === 0 && !['ADMIN_ACCES', 'ADMIN_FONCTIONNEL', 'AUDITEUR'].some(x => this.session.aModule(x));
  });

  changerPeriode(id: string) { this.session.periodeId.set(id); }
}
