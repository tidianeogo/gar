import { Component, HostListener, Input, effect, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { AvancementVue, DecaissementsVue, DetailNoeud, PhaseVue, PointHistorique } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { CourbeSComponent } from '../../shared/courbe-s.component';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from '../../shared/format.pipes';
import { KpisComponent } from '../../shared/kpis.component';
import { TableNoeudsComponent } from '../../shared/table-noeuds.component';
import { NouveauNoeudComponent } from './nouveau-noeud.component';
import { GouvernanceNoeudComponent } from './gouvernance-noeud.component';
import { LivrablesNoeudComponent } from './livrables-noeud.component';
import { DeblocageComponent } from '../../shared/deblocage.component';

type Onglet = 'synthese' | 'planification' | 'gouvernance' | 'livrables' | 'saisies' | 'acteurs' | 'historique';
const ONGLETS: Onglet[] = ['synthese', 'planification', 'gouvernance', 'livrables', 'saisies', 'acteurs', 'historique'];

@Component({
  selector: 'gar-noeud',
  standalone: true,
  imports: [RouterLink, FormsModule, DatePipe, KpisComponent, CourbeSComponent, TableNoeudsComponent, NouveauNoeudComponent, GouvernanceNoeudComponent, LivrablesNoeudComponent, DeblocageComponent,
    PctPipe, IebPipe, MontantPipe, LibellePipe],
  templateUrl: './noeud.component.html',
  styles: [`
    .blocages { margin: 6px 0 0; padding-left: 20px; }
    .phases-barre { display: flex; height: 34px; border: 1px solid var(--filet-fort); margin: 8px 0 20px; }
    .phases-barre > div { position: relative; border-right: 1px solid #fff; background: var(--surface-2); overflow: hidden; }
    .phases-barre > div > span { position: absolute; inset: 0 auto 0 0; background: var(--encre); opacity: .9; }
    .phases-barre > div > b { position: relative; z-index: 1; font-size: 12px; padding: 0 6px; line-height: 34px; color: #fff; mix-blend-mode: difference; white-space: nowrap; }
    .jalon { display: flex; gap: 10px; align-items: center; padding: 6px 0; border-bottom: 1px dashed var(--filet); font-size: 14px; }
    .jalon .poids { width: 70px; text-align: right; color: var(--encre-3); }
    .mini { width: 90px; }
    .mini-date { width: 150px; }
    .bloc-phase { margin-bottom: 18px; }
    .tete-phase { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; align-items: center; }
    .lecture { font-size: 14px; }
    .lecture dt { color: var(--encre-3); font-size: 12px; text-transform: uppercase; letter-spacing: .08em; margin-top: 10px; }
    .lecture dd { margin: 2px 0 0; }
    .rouvrir { flex: 1 1 100%; display: grid; gap: 6px; }
    .rouvrir label { font-size: 13px; color: var(--encre-3); }
    .rouvrir .ligne { display: flex; gap: 10px; flex-wrap: wrap; }
    .rouvrir input { flex: 1 1 320px; min-width: 0; }
    .barre-onglets { display: flex; align-items: flex-end; gap: 16px; border-bottom: 1px solid var(--filet); margin-bottom: 24px; }
    .barre-onglets .onglets { flex: 1; min-width: 0; border-bottom: none; margin-bottom: 0; }
    .nav-arbre { position: relative; display: flex; gap: 6px; padding-bottom: 6px; flex: 0 0 auto; }
    .nav-arbre > button { width: 34px; height: 30px; border: 1px solid var(--filet-fort); background: var(--fond, #fff); color: var(--encre); font-size: 16px; line-height: 1; cursor: pointer; }
    .nav-arbre > button:hover:not(:disabled) { border-color: var(--encre); background: var(--surface); }
    .nav-arbre > button:disabled { opacity: .35; cursor: default; }
    .nav-arbre > button:focus-visible { outline: 2px solid var(--cyan); outline-offset: 1px; }
    .menu-enfants { position: absolute; right: 0; top: 100%; z-index: 30; min-width: 280px; max-width: 420px; max-height: 360px; overflow-y: auto;
      background: var(--fond, #fff); border: 1px solid var(--filet-fort); box-shadow: 0 8px 24px rgba(14,14,71,.14); padding: 6px 0; }
    .menu-enfants .tete { padding: 6px 14px; font-size: 11px; letter-spacing: .12em; text-transform: uppercase; color: var(--encre-3); }
    .menu-enfants button { display: flex; gap: 10px; width: 100%; text-align: left; background: none; border: none; padding: 8px 14px; font: inherit; font-size: 14px; color: var(--encre); cursor: pointer; }
    .menu-enfants button:hover, .menu-enfants button:focus-visible { background: var(--surface); outline: none; }
    .menu-enfants .code { color: var(--encre-3); min-width: 48px; font-variant-numeric: tabular-nums; }
  `]
})
export class NoeudComponent {
  private api = inject(ApiService);
  router = inject(Router);
  session = inject(SessionService);

  private idCourant = signal<string>('');
  @Input() set id(v: string) { this.idCourant.set(v); this.menuEnfants.set(false); }
  /** Onglet porté par l'URL (?onglet=…) : il est conservé quand on monte ou descend dans l'arbre. */
  @Input('onglet') set ongletUrl(v: string | undefined) { if (v && ONGLETS.includes(v as Onglet)) this.onglet.set(v as Onglet); }
  menuEnfants = signal(false);

  d = signal<DetailNoeud | null>(null);
  hist = signal<PointHistorique[]>([]);
  onglet = signal<Onglet>('synthese');
  erreur = signal<string | null>(null);
  info = signal<string | null>(null);
  creation = signal(false);
  av = signal<AvancementVue | null>(null);
  dec = signal<DecaissementsVue | null>(null);

  // formulaires de planification
  phasesEdit: { id: string; code: string; libelle: string; poids: number; debutPrevu: string | null; finPrevue: string | null }[] = [];
  motif = '';
  nouveauJalon: Record<string, { libelle: string; poidsDansPhase: number | null; datePrevue: string | null }> = {};
  nouveauBudget = { libelle: '', sourceFinancement: '', aeInitial: null as number | null, montantInitial: null as number | null, exercice: new Date().getFullYear() };
  poidsEnfants: Record<string, number> = {};
  partPoids(id: string): number {
    const total = Object.values(this.poidsEnfants).reduce((a, b) => a + (Number(b) || 0), 0);
    return total > 0 ? (Number(this.poidsEnfants[id]) || 0) / total * 100 : 0;
  }

  constructor() {
    effect(() => {
      const id = this.idCourant();
      const p = this.session.periodeId();
      if (id) this.charger(id, p);
    }, { allowSignalWrites: true });
  }

  charger(id = this.idCourant(), p = this.session.periodeId()) {
    this.erreur.set(null);
    this.api.noeud(id, p).subscribe({
      next: d => {
        this.d.set(d);
        this.phasesEdit = d.phases.map(x => ({ id: x.id, code: x.code, libelle: x.libelle, poids: Number(x.poids), debutPrevu: x.debutPrevu, finPrevue: x.finPrevue }));
        d.phases.forEach(x => this.nouveauJalon[x.id] ??= { libelle: '', poidsDansPhase: null, datePrevue: null });
        this.poidsEnfants = Object.fromEntries(d.enfants.map(e => [e.id, Number(e.poidsStrategique)]));
        // l'onglet « Saisies » n'existe qu'aux niveaux qui portent la saisie
        if (this.onglet() === 'saisies' && !d.noeud.porteSaisie) this.onglet.set('synthese');
        if (this.onglet() === 'saisies') this.chargerSaisies();
      },
      error: e => this.erreur.set(messageErreur(e))
    });
    this.api.historique(id).subscribe({ next: h => this.hist.set(h), error: () => this.hist.set([]) });
  }

  peut(p: string) { return this.d()?.permissions.includes(p) ?? false; }
  get complet() { return this.d()?.noeud.acces === 'COMPLET'; }
  sommePhases() { return this.phasesEdit.reduce((s, p) => s + (Number(p.poids) || 0), 0); }
  sommeJalons(ph: PhaseVue) { return ph.jalons.reduce((s, j) => s + Number(j.poidsDansPhase), 0); }
  nomNiveauEnfant() { const n = this.d()?.noeud; return n ? (this.session.niveau(n.niveauRang + 1)?.libelle ?? 'élément').toLowerCase() : ''; }

  ouvrir(o: Onglet) {
    this.onglet.set(o);
    if (o === 'saisies') this.chargerSaisies();
    this.router.navigate([], { queryParams: { onglet: o === 'synthese' ? null : o }, queryParamsHandling: 'merge', replaceUrl: true });
  }

  // ---- navigation verticale dans l'arbre, en restant sur le même onglet
  parent() { const a = this.d()?.ancetres ?? []; return a.length ? a[a.length - 1] : null; }
  aller(id: string) {
    this.menuEnfants.set(false);
    const o = this.onglet();
    this.router.navigate(['/noeud', id], { queryParams: { onglet: o === 'synthese' ? null : o } });
  }
  ongletQP() { const o = this.onglet(); return o === 'synthese' ? {} : { onglet: o }; }
  monter() { const p = this.parent(); if (p) this.aller(p.id); }
  descendre() {
    const e = this.d()?.enfants ?? [];
    if (e.length === 1) this.aller(e[0].id); else if (e.length) this.menuEnfants.set(!this.menuEnfants());
  }
  /** Alt + ↑ remonte au parent, Alt + ↓ descend (ou ouvre la liste des sous-éléments), Échap ferme la liste. */
  @HostListener('document:keydown', ['$event'])
  clavier(ev: KeyboardEvent) {
    const cible = ev.target as HTMLElement | null;
    if (cible && /^(INPUT|TEXTAREA|SELECT)$/.test(cible.tagName)) return;
    if (ev.key === 'Escape') { this.menuEnfants.set(false); return; }
    if (!ev.altKey) return;
    if (ev.key === 'ArrowUp') { ev.preventDefault(); this.monter(); }
    if (ev.key === 'ArrowDown') { ev.preventDefault(); this.descendre(); }
  }

  private ok(msg: string) { this.info.set(msg); this.erreur.set(null); setTimeout(() => this.info.set(null), 4000); this.charger(); }
  private ko(e: unknown) { this.erreur.set(messageErreur(e)); this.info.set(null); }

  enregistrerPhases() {
    this.api.planifierPhases(this.idCourant(), this.phasesEdit.map(p => ({ id: p.id, poids: p.poids, debutPrevu: p.debutPrevu, finPrevue: p.finPrevue })), this.motif || undefined)
      .subscribe({ next: () => { this.motif = ''; this.ok('Phases enregistrées. Les consolidations sont recalculées.'); }, error: e => this.ko(e) });
  }

  ajouterJalon(phaseId: string) {
    const j = this.nouveauJalon[phaseId];
    this.api.ajouterJalon(phaseId, j).subscribe({ next: () => { this.nouveauJalon[phaseId] = { libelle: '', poidsDansPhase: null, datePrevue: null }; this.ok('Jalon ajouté.'); }, error: e => this.ko(e) });
  }
  supprimerJalon(id: string) { this.api.supprimerJalon(id).subscribe({ next: () => this.ok('Jalon supprimé.'), error: e => this.ko(e) }); }

  ajouterBudget() {
    this.api.ajouterBudget(this.idCourant(), this.nouveauBudget).subscribe({
      next: () => { this.nouveauBudget = { libelle: '', sourceFinancement: '', aeInitial: null, montantInitial: null, exercice: new Date().getFullYear() }; this.ok('Ligne budgétaire ajoutée.'); },
      error: e => this.ko(e)
    });
  }
  reviserBudget(id: string, ae: string, cp: string) {
    const motif = this.d()?.noeud.statut === 'BROUILLON' ? undefined : prompt('Motif de la révision budgétaire') ?? undefined;
    this.api.modifierBudget(id, { aeRevise: Number(ae), montantRevise: Number(cp), motif }).subscribe({ next: () => this.ok('Budget révisé.'), error: e => this.ko(e) });
  }
  supprimerBudget(id: string) { this.api.supprimerBudget(id).subscribe({ next: () => this.ok('Ligne supprimée.'), error: e => this.ko(e) }); }

  enregistrerPoids() {
    const d = this.d();
    if (!d) return;
    const modifies = d.enfants.filter(e => Number(e.poidsStrategique) !== Number(this.poidsEnfants[e.id]));
    let restant = modifies.length;
    if (!restant) return;
    modifies.forEach(e => this.api.modifierNoeud(e.id, { poidsStrategique: this.poidsEnfants[e.id], motif: this.motif || undefined }).subscribe({
      next: () => { if (--restant === 0) { this.motif = ''; this.ok('Poids stratégiques enregistrés.'); } },
      error: err => this.ko(err)
    }));
  }

  // retour affiché à côté des boutons d'état (le bandeau du haut de page n'est pas visible en bas de l'onglet)
  erreurAction = signal<string | null>(null);
  infoAction = signal<string | null>(null);
  enCours = signal(false);
  private readonly MESSAGES: Record<string, string> = {
    PLANIFIE: 'Planification validée : elle sert désormais de référence de base. Toute révision demandera un motif.',
    EN_COURS: 'Exécution démarrée.', CLOS: 'Élément clos.',
  };

  phasesModifiees(): boolean {
    const d = this.d(); if (!d) return false;
    return d.phases.some(p => {
      const e = this.phasesEdit.find(x => x.id === p.id);
      return !!e && (Number(e.poids) !== Number(p.poids) || (e.debutPrevu || null) !== (p.debutPrevu || null) || (e.finPrevue || null) !== (p.finPrevue || null));
    });
  }

  motifReouverture = '';
  /** Réouverture d'un élément clos : réservée aux responsables (permission planifier), motif obligatoire. */
  rouvrir() {
    const motif = this.motifReouverture.trim(); if (!motif) return;
    this.erreurAction.set(null); this.infoAction.set(null); this.enCours.set(true);
    this.api.modifierNoeud(this.idCourant(), { statut: 'EN_COURS', motif }).subscribe({
      next: () => { this.enCours.set(false); this.motifReouverture = ''; this.infoAction.set('Élément rouvert : il est de nouveau en cours. Le motif est tracé dans le journal d\'audit.'); this.charger(); },
      error: e => { this.enCours.set(false); this.erreurAction.set(messageErreur(e)); }
    });
  }

  changerStatut(statut: string) {
    this.erreurAction.set(null); this.infoAction.set(null); this.enCours.set(true);
    this.api.modifierNoeud(this.idCourant(), { statut }).subscribe({
      next: () => { this.enCours.set(false); this.infoAction.set(this.MESSAGES[statut] ?? 'Statut mis à jour.'); this.charger(); },
      error: e => { this.enCours.set(false); this.erreurAction.set(messageErreur(e)); }
    });
  }

  supprimer() {
    const d = this.d();
    if (!d || !confirm(`Supprimer « ${d.noeud.libelle} » ? Cette action est définitive.`)) return;
    this.api.supprimerNoeud(d.noeud.id).subscribe({ next: () => this.router.navigate(d.noeud.parentId ? ['/noeud', d.noeud.parentId] : ['/arbre']), error: e => this.ko(e) });
  }

  chargerSaisies() {
    const d = this.d();
    if (!d?.noeud.porteSaisie) return;
    const p = this.session.periodeId();
    if (this.peut('LIRE_SAISIES') || this.peut('SAISIR_AVANCEMENT')) this.api.avancement(d.noeud.id, p).subscribe({ next: a => this.av.set(a), error: () => this.av.set(null) });
    if (this.peut('LIRE_SAISIES') || this.peut('SAISIR_DECAISSEMENT')) this.api.decaissements(d.noeud.id, p).subscribe({ next: x => this.dec.set(x), error: () => this.dec.set(null) });
  }

  contester(type: string, id: string) {
    const motif = prompt('Constat de vérification (obligatoire) :');
    if (!motif) return;
    this.api.contester(type, id, motif).subscribe({ next: () => { this.ok('Saisie contestée : elle est retirée des consolidations jusqu\'à correction.'); this.chargerSaisies(); }, error: e => this.ko(e) });
  }

  ouvrirPiece(id: string) { this.api.lienPiece(id).subscribe({ next: l => window.open(l.url, '_blank'), error: e => this.ko(e) }); }
}
