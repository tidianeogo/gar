import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../core/auth.service';
import { ApiService } from '../core/api.service';
import { CampagneVue } from '../core/modeles';
import { SessionService } from '../core/session.service';
import { LogoComponent } from '../shared/logo.component';
import { LibellePipe } from '../shared/format.pipes';

interface Lien { route: string; libelle: string; exact?: boolean; compteur?: number; }
interface Groupe { num: string; titre: string; liens: Lien[]; }

/** Pages d'où l'on ouvre la fiche d'un nœud : elles restent surlignées pendant la consultation de la fiche. */
const ORIGINES_NOEUD = ['/', '/arbre', '/contribution', '/alertes', '/gouvernance', '/correlation', '/validations', '/saisies'];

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
  /** Éléments en attente de validation (E-COM-02) et campagne en cours, rappelés dans le menu. */
  nbValidations = signal(0);
  campagne = signal<CampagneVue | null>(null);
  private api = inject(ApiService);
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
      // Spécification v0.2 : le GAR d'abord (cadre de performance, documents, travail), puis le suivi des projets hérité.
      const num = () => String(g.length + 1).padStart(2, '0');
      g.push({ num: num(), titre: 'Cadre de performance', liens: [
        { route: '/performance', libelle: 'Tableau de bord', exact: true },
        { route: '/performance/referentiel', libelle: 'Référentiels CMR' },
        { route: '/performance/cmr', libelle: 'CMR du ministère' },
        { route: '/performance/suivi', libelle: 'Suivi de la performance' },
      ] });
      g.push({ num: num(), titre: 'Documents du GAR', liens: [
        { route: '/documents/pap', libelle: 'Élaboration des PAP' },
        { route: '/documents/dppd', libelle: 'Élaboration du DPPD' },
      ] });
      g.push({ num: num(), titre: 'Travail', liens: [
        { route: '/travail/validations', libelle: 'Mes validations', compteur: this.nbValidations() },
        { route: '/travail/historique', libelle: 'Historique' },
      ] });
      const projets: Lien[] = [
        { route: '/', libelle: 'Tableau de bord des projets', exact: true },
        { route: '/arbre', libelle: 'Arbre des résultats' },
        { route: '/contribution', libelle: 'Ma contribution' },
        { route: '/alertes', libelle: 'Alertes' },
        { route: '/gouvernance', libelle: 'Gouvernance et livrables' },
      ];
      if (s.aRole('CG', 'CPROG', 'RPROG', 'RACTION')) projets.push({ route: '/correlation', libelle: 'Corrélation APP / TCB' });
      if (s.aRole('AGENT_PHYSIQUE', 'AGENT_FINANCIER')) projets.push({ route: '/saisies', libelle: 'Mes saisies' });
      if (s.aRole('RACTIVITE', 'RACTION', 'RPROG', 'CPROG')) projets.push({ route: '/validations', libelle: 'Saisies à valider' });
      g.push({ num: num(), titre: 'Suivi des projets', liens: projets });
    }
    const admin: Lien[] = [];
    if (roles.size > 0 && s.aRole('DPB', 'CPROG')) admin.push({ route: '/admin/gabarits', libelle: 'Gabarits des documents' });
    if (s.aModule('ADMIN_ACCES')) admin.push({ route: '/admin/acces', libelle: 'Comptes et habilitations' });
    if (s.aModule('ADMIN_FONCTIONNEL')) admin.push({ route: '/admin/parametrage', libelle: 'Paramétrage' });
    if (s.aModule('AUDITEUR') || s.aModule('ADMIN_ACCES') || s.aModule('ADMIN_FONCTIONNEL')) admin.push({ route: '/admin/audit', libelle: "Journal d'audit" });
    if (admin.length) g.push({ num: String(g.length + 1).padStart(2, '0'), titre: 'Administration', liens: admin });
    return g;
  });

  constructor() {
    effect(() => {
      if (this.session.roles().size === 0) return;
      untracked(() => {
        this.api.validationsGar().subscribe({ next: l => this.nbValidations.set(l.length), error: () => {} });
        this.api.perfCampagnes().subscribe({ next: l => {
          const an = new Date().getFullYear();
          this.campagne.set(l.find(c => c.exercice === an) ?? l[0] ?? null);
        }, error: () => {} });
      });
    });
    // Le compteur se rafraîchit à chaque navigation (une validation traitée disparaît de la liste).
    this.router.events.pipe(filter(e => e instanceof NavigationEnd)).subscribe(() => {
      if (this.session.roles().size) this.api.validationsGar().subscribe({ next: l => this.nbValidations.set(l.length), error: () => {} });
    });
  }

  sansRole = computed(() => {
    const m = this.session.moi();
    return !!m && !m.plateforme && this.session.roles().size === 0 && !['ADMIN_ACCES', 'ADMIN_FONCTIONNEL', 'AUDITEUR'].some(x => this.session.aModule(x));
  });

  changerPeriode(id: string) { this.session.periodeId.set(id); }
}
