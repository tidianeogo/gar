import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { ActionRef, ElementRef, ProgrammeRef, ReferentielPerf } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';
import { Observable } from 'rxjs';
import { ExplorateurComponent, NoeudExplo } from '../../shared/explorateur.component';

type Sigle = 'OG' | 'OS' | 'RA' | 'IND';
interface DonneeRef { genre: 'element' | 'programme' | 'action' | 'groupe'; type?: TypeRef; e?: ElementRef; sigle?: Sigle; p?: ProgrammeRef; a?: ActionRef; detail?: string; }

type TypeRef = 'objectifs' | 'resultats' | 'indicateurs';
interface Formulaire {
  type: TypeRef; id?: string; nature?: 'GENERAL' | 'SPECIFIQUE'; titre: string;
  code?: string; libelle: string; programmeId?: string; objectifGeneralId?: string; actions?: string[]; actionId?: string;
  resultatAttenduId?: string; descriptionLongue?: string; format?: string; unite?: string; sensSouhaite?: string;
  periodiciteMesure?: string; poids?: number; axePnd?: string; motifCorrection?: string;
}

const LIBELLES_ETAT: Record<string, string> = { BROUILLON: 'Brouillon', SOUMIS: 'Soumis', VALIDE: 'Validé', NOMBRE: 'nombre', POURCENTAGE: '%', DATE: 'date' };

/** E-PERF-01 · Référentiels CMR : objectif général › programme › objectif spécifique › action › résultat attendu › indicateur. */
@Component({
  selector: 'gar-referentiel-perf',
  standalone: true,
  imports: [FormsModule, LibellePipe, NgTemplateOutlet, ExplorateurComponent],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">E-PERF-01</span>Cadre de performance</div>
        <h1>Référentiels CMR</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Objectifs, résultats attendus et indicateurs pondérés. Aucun élément n'est supprimé : il est rendu obsolète avec sa dernière année de validité.</div>
      </div>
      <div class="actions">
        <label style="display:flex;gap:6px;align-items:center;font-weight:400"><input type="checkbox" style="width:auto" [ngModel]="voirObsoletes()" (ngModelChange)="voirObsoletes.set($event)"> Voir les obsolètes</label>
        <div class="bascule-vue" role="group" aria-label="Présentation">
          <button type="button" class="btn petit" [class.secondaire]="vue() !== 'explorer'" (click)="vue.set('explorer')">Explorer</button>
          <button type="button" class="btn petit" [class.secondaire]="vue() !== 'ensemble'" (click)="vue.set('ensemble')">Vue d'ensemble</button>
        </div>
        @if (ref()?.droitsMinistere?.ecrire && !fige()) { <button class="btn" (click)="nouvelObjectif('GENERAL')">Objectif général</button> }
      </div>
    </div>
    @if (ref(); as r) {
      <div class="message" [class.attention]="r.gel.gel !== 'LIBRE'"><strong>{{ r.gel.gel === 'LIBRE' ? 'Référentiel modifiable' : r.gel.gel === 'CORRECTION' ? 'Correction encadrée' : 'Référentiel figé' }}</strong> · {{ r.gel.explication }}</div>
    }
    <p class="petit discret">Circuits : objectifs spécifiques, résultats attendus et indicateurs saisis par programme (CIR-01) ; objectifs généraux saisis au niveau du ministère par la CEP ou le contrôle de gestion et rattachés à un axe du PND (CIR-02). La validation revient au CPROG.</p>
    @if (message()) { <div class="message succes">{{ message() }}</div> }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    @if (ref() && vue() === 'explorer') {
      <gar-explorateur [racine]="arbre()" cleUrl="n">
        <ng-template #detail let-n>
          @if (donnee(n); as d) {
            @if (d.genre === 'element') {
              @if (d.detail) { <p class="discret" style="margin:0 0 6px">{{ d.detail }}</p> }
              @if (d.e!.motif && d.e!.etat === 'BROUILLON') { <p class="discret" style="margin:0 0 6px">Renvoyé : « {{ d.e!.motif }} »</p> }
              <div class="outils-niveau"><ng-container *ngTemplateOutlet="outils; context: { $implicit: d.e, type: d.type }" /></div>
            }
            @if (d.genre === 'groupe' && ref()!.droitsMinistere.ecrire && !fige()) {
              <div class="outils-niveau"><button class="btn petit secondaire" (click)="nouvelObjectif('GENERAL')">+ Objectif général</button></div>
            }
            @if (d.genre === 'programme' && ecrireProgramme(d.p!) && !fige()) {
              <div class="outils-niveau"><button class="btn petit secondaire" (click)="nouvelObjectif('SPECIFIQUE', d.p)">+ Objectif spécifique</button></div>
            }
            @if (d.genre === 'action' && d.p && ecrireProgramme(d.p) && !fige()) {
              <div class="outils-niveau"><button class="btn petit secondaire" (click)="nouveauResultat(d.a!)">+ Résultat attendu</button></div>
            }
          }
        </ng-template>
        <ng-template #feuille let-n>
          <div class="fin-niveau discret">@if (donnee(n)?.sigle === 'IND') { Un indicateur est le dernier niveau de la chaîne de performance. } @else { Aucun sous-élément pour l'instant. }
            <strong>Échap</strong> pour remonter.</div>
        </ng-template>
      </gar-explorateur>
    }

    @if (ref(); as r) { @if (vue() === 'ensemble') {
      <div class="section">
        <h3>Objectifs généraux du ministère {{ r.codeMinistere }}</h3>
        <p class="petit discret">Axes du PND lus à la source : {{ r.sourceCadrage }}.</p>
        <ul class="arbre-perf">
          @for (og of generaux(); track og.id) {
            <li>
              <ng-container *ngTemplateOutlet="ligne; context: { $implicit: og, type: 'objectifs', sigle: 'OG', detail: og.details['axePnd'] ? 'Axe PND ' + og.details['axePnd'] + ' · ' + og.details['axePndLibelle'] : 'Axe du PND non renseigné' }"></ng-container>
            </li>
          }
        </ul>
      </div>

      @for (p of r.programmes; track p.id) {
        <div class="section cadran">
          <div class="tete">
            <div><span class="type-perf">Programme</span> <strong>{{ p.code }} · {{ p.libelle }}</strong></div>
            @if (ecrireProgramme(p) && !fige()) { <button class="btn petit secondaire" (click)="nouvelObjectif('SPECIFIQUE', p)">+ Objectif spécifique</button> }
          </div>
          <div class="corps">
            <ul class="arbre-perf">
              @for (os of specifiques(p.id); track os.id) {
                <li>
                  <ng-container *ngTemplateOutlet="ligne; context: { $implicit: os, type: 'objectifs', sigle: 'OS', detail: 'Contribue à ' + codeObjectif(os.details['objectifGeneralId']) }"></ng-container>
                  <ul>
                    @for (a of actionsDe(p, os.id); track a.id) {
                      <li>
                        <div class="ligne-perf">
                          <span class="type-perf">Action</span><span class="code">{{ a.code }}</span><span class="lib">{{ a.libelle }}</span>
                          @if (ecrireProgramme(p) && !fige()) { <span class="outils"><button class="btn petit lien" (click)="nouveauResultat(a)">+ Résultat attendu</button></span> }
                        </div>
                        <ul>
                          @for (ra of resultatsDe(a.id); track ra.id) {
                            <li>
                              <ng-container *ngTemplateOutlet="ligne; context: { $implicit: ra, type: 'resultats', sigle: 'RA' }"></ng-container>
                              <ul>
                                @for (i of indicateursDe(ra.id); track i.id) {
                                  <li><ng-container *ngTemplateOutlet="ligne; context: { $implicit: i, type: 'indicateurs', sigle: 'IND',
                                    detail: (i.details['format'] | libelle) + (i.details['unite'] ? ' (' + i.details['unite'] + ')' : '') + ' · ' + (i.details['sensSouhaite'] | libelle) + ' · ' + (i.details['periodiciteMesure'] | libelle) + ' · poids ' + i.details['poids'] }"></ng-container></li>
                                }
                              </ul>
                            </li>
                          }
                        </ul>
                      </li>
                    }
                  </ul>
                </li>
              }
              @if (actionsSansObjectif(p).length) {
                <li><div class="ligne-perf"><span class="discret">Actions non rattachées à un objectif spécifique :
                  @for (a of actionsSansObjectif(p); track a.id) { <strong>{{ a.code }}</strong> {{ a.libelle }}@if (!$last) {, } }</span></div></li>
              }
            </ul>
          </div>
        </div>
      }
    } }
  </div>

  <ng-template #ligne let-e let-type="type" let-sigle="sigle" let-detail="detail">
    @if (voirObsoletes() || e.statut !== 'OBSOLETE') {
    <div class="ligne-perf" [class.obsolete]="e.statut === 'OBSOLETE'">
      <span class="type-perf">{{ sigle }}</span>
      <span class="code">{{ e.code }}</span>
      <span class="lib">{{ e.libelle }}@if (detail) { <br><small class="discret">{{ detail }}</small> }
        @if (e.motif && e.etat === 'BROUILLON') { <br><small class="discret">Renvoyé : « {{ e.motif }} »</small> }</span>
      <span class="pastille" [class]="e.statut === 'OBSOLETE' ? 'OBSOLETE' : e.etat">{{ e.statut === 'OBSOLETE' ? 'Obsolète après ' + e.anneeFinValidite : (e.etat | libelle) }}</span>
      <span class="outils"><ng-container *ngTemplateOutlet="outils; context: { $implicit: e, type: type }" /></span>
    </div>
    }
  </ng-template>

  <ng-template #outils let-e let-type="type">
        @if (e.statut !== 'OBSOLETE' && !fige()) {
          @if (e.droits.ecrire && (e.etat === 'BROUILLON' || e.etat === 'VALIDE')) { <button class="btn petit lien" (click)="editer(type, e)">Éditer</button> }
          @if (e.droits.ecrire && e.etat === 'BROUILLON') { <button class="btn petit secondaire" (click)="transition(type, e, 'soumettre')">Soumettre</button> }
          @if (e.droits.valider && e.prochaineEtape) {
            <button class="btn petit ok" (click)="transition(type, e, 'valider')" [title]="e.prochaineEtape">Valider</button>
            <button class="btn petit secondaire" (click)="avecMotif(type, e, 'rejeter')">Rejeter</button>
          }
          @if (e.prochaineEtape && !e.droits.valider) { <small class="discret">{{ e.prochaineEtape }}</small> }
          @if (e.droits.retourner && !e.droits.valider && e.etat !== 'BROUILLON') { <button class="btn petit secondaire" (click)="avecMotif(type, e, 'retourner')">Retour pour correction</button> }
          @if (type === 'resultats' && e.droits.ecrire) { <button class="btn petit lien" (click)="nouvelIndicateur(e)">+ Indicateur</button> }
          @if (e.droits.ecrire) { <button class="btn petit lien" (click)="obsolete(type, e)">Rendre obsolète</button> }
        } @else if (e.droits.ecrire && !fige()) { <button class="btn petit lien" (click)="transition(type, e, 'reactiver')">Réactiver</button> }
  </ng-template>

  @if (form(); as f) {
    <div class="voile" (click)="form.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <button class="fermer" (click)="form.set(null)">×</button>
        <h2>{{ f.titre }}</h2>
        @if (!f.id) { <div class="champ"><label>Code (facultatif, généré sinon)</label><input [(ngModel)]="f.code"></div> }
        <div class="champ"><label>Libellé</label><textarea rows="2" [(ngModel)]="f.libelle" [attr.maxlength]="250"></textarea></div>
        @if (f.type === 'objectifs' && f.nature === 'GENERAL') {
          <div class="champ"><label>Axe du PND (MS Cadrage)</label>
            <select [(ngModel)]="f.axePnd"><option [ngValue]="undefined">—</option>
              @for (a of ref()?.axesPnd ?? []; track a.codeAxe) { <option [ngValue]="a.codeAxe">{{ a.codeAxe }} · {{ a.libelle }}</option> }</select></div>
        }
        @if (f.type === 'objectifs' && f.nature === 'SPECIFIQUE') {
          <div class="champ"><label>Objectif général auquel il contribue</label>
            <select [(ngModel)]="f.objectifGeneralId"><option [ngValue]="undefined">—</option>
              @for (og of generaux(); track og.id) { <option [ngValue]="og.id">{{ og.code }} · {{ og.libelle }}</option> }</select></div>
          <div class="champ"><label>Actions du programme portées par cet objectif</label>
            @for (a of actionsProgramme(f.programmeId); track a.id) {
              <label style="font-weight:400;display:flex;gap:8px"><input type="checkbox" style="width:auto" [checked]="f.actions?.includes(a.id)" (change)="basculer(f, a.id)"> {{ a.code }} · {{ a.libelle }}</label>
            }
          </div>
        }
        @if (f.type === 'indicateurs') {
          <div class="champ"><label>Description</label><textarea rows="2" [(ngModel)]="f.descriptionLongue"></textarea></div>
          <div class="grille-2-egal">
            <div class="champ"><label>Format</label><select [(ngModel)]="f.format"><option value="NOMBRE">Nombre</option><option value="POURCENTAGE">Pourcentage</option><option value="DATE">Date</option></select></div>
            <div class="champ"><label>Unité</label><input [(ngModel)]="f.unite" [disabled]="f.format !== 'NOMBRE'" placeholder="km, agents, FCFA…"></div>
            <div class="champ"><label>Sens d'amélioration</label><select [(ngModel)]="f.sensSouhaite"><option value="HAUSSE">À la hausse</option><option value="BAISSE">À la baisse</option></select></div>
            <div class="champ"><label>Périodicité de mesure</label><select [(ngModel)]="f.periodiciteMesure"><option value="TRIMESTRIELLE">Trimestrielle</option><option value="SEMESTRIELLE">Semestrielle</option></select></div>
            <div class="champ"><label>Pondération dans l'action</label><input type="number" min="0" step="0.5" [(ngModel)]="f.poids"></div>
          </div>
          <div class="aide">Un indicateur de format date se saisit sous la forme AAAAMMJJ (ex. 20271231).</div>
        }
        @if (correction()) {
          <div class="champ"><label>Motif de la correction (obligatoire, tracé dans l'historique)</label><textarea rows="2" [(ngModel)]="f.motifCorrection"></textarea></div>
        }
        <div class="actions" style="margin-top:16px"><button class="btn" (click)="enregistrer(f)">Enregistrer en brouillon</button><button class="btn secondaire" (click)="form.set(null)">Annuler</button></div>
      </div>
    </div>
  }`,
  styles: [`
    .bascule-vue { display: inline-flex; gap: 0; }
    .bascule-vue .btn + .btn { margin-left: -1px; }
    .outils-niveau { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; padding: 10px 0 4px; border-top: 1px solid var(--filet); margin-top: 8px; }
    .fin-niveau { margin-top: 14px; padding: 14px 16px; border: 1px dashed var(--filet-fort); background: var(--surface); font-size: 14px; }
  `]
})
export class ReferentielPerfComponent {
  private api = inject(ApiService);
  ref = signal<ReferentielPerf | null>(null);
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  form = signal<Formulaire | null>(null);
  voirObsoletes = signal(false);
  vue = signal<'explorer' | 'ensemble'>('explorer');

  /** Chaîne de performance en table des matières : OG du ministère, puis programme › OS › action › RA › indicateur. */
  arbre = computed<NoeudExplo>(() => {
    const r = this.ref();
    const voir = this.voirObsoletes();
    const garde = (e: ElementRef) => voir || e.statut !== 'OBSOLETE';
    const el = (type: TypeRef, sigle: Sigle, e: ElementRef, enfants: NoeudExplo[] | undefined, sousTitre: string, detail?: string): NoeudExplo => ({
      id: e.id, code: e.code, titre: e.libelle, sousTitre: detail ? sousTitre + ' · ' + detail : sousTitre, attenue: e.statut === 'OBSOLETE',
      pastille: e.statut === 'OBSOLETE' ? { classe: 'OBSOLETE', libelle: 'Obsolète après ' + e.anneeFinValidite } : { classe: e.etat, libelle: LIBELLES_ETAT[e.etat] ?? e.etat },
      nbEnfants: enfants?.length ?? 0, enfants: enfants ?? [], donnee: { genre: 'element', type, e, sigle, detail } as DonneeRef,
    });
    if (!r) return { id: 'ref', titre: 'Référentiels CMR', nbEnfants: 0, enfants: [] };
    const indicateurs = (raId: string) => r.indicateurs.filter(i => i.parentId === raId && garde(i)).map(i =>
      el('indicateurs', 'IND', i, [], 'Indicateur', `${i.details['unite'] || LIBELLES_ETAT[i.details['format']] || i.details['format']} · poids ${i.details['poids']}`));
    const resultats = (aId: string) => r.resultats.filter(x => x.parentId === aId && garde(x)).map(x => el('resultats', 'RA', x, indicateurs(x.id), 'Résultat attendu'));
    const action = (p: ProgrammeRef, a: ActionRef): NoeudExplo => {
      const enf = resultats(a.id);
      return { id: a.id, code: a.code, titre: a.libelle, sousTitre: 'Action', nbEnfants: enf.length, enfants: enf, donnee: { genre: 'action', p, a } as DonneeRef };
    };
    const og = r.objectifs.filter(o => o.type === 'GENERAL' && garde(o)).map(o =>
      el('objectifs', 'OG', o, [], 'Objectif général', o.details['axePnd'] ? 'axe PND ' + o.details['axePnd'] : 'axe du PND non renseigné'));
    const programmes = r.programmes.map(p => {
      const os = this.specifiques(p.id).filter(garde).map(o => {
        const acts = this.actionsDe(p, o.id).map(a => action(p, a));
        return el('objectifs', 'OS', o, acts, 'Objectif spécifique', 'contribue à ' + this.codeObjectif(o.details['objectifGeneralId']));
      });
      const libres = this.actionsSansObjectif(p);
      const enf = [...os];
      if (libres.length) enf.push({ id: 'libres-' + p.id, titre: 'Actions non rattachées à un objectif spécifique', sousTitre: 'À rattacher', nbEnfants: libres.length,
        enfants: libres.map(a => action(p, a)), donnee: { genre: 'groupe' } as DonneeRef });
      return { id: p.id, code: p.code, titre: p.libelle, sousTitre: 'Programme', nbEnfants: enf.length, enfants: enf, donnee: { genre: 'programme', p } as DonneeRef } as NoeudExplo;
    });
    const groupeOg: NoeudExplo = { id: 'og', titre: 'Objectifs généraux du ministère ' + r.codeMinistere, sousTitre: 'Rattachés aux axes du PND (' + r.sourceCadrage + ')',
      description: 'Objectifs portés au niveau du ministère, saisis par la CEP ou le contrôle de gestion et validés par le CPROG.',
      nbEnfants: og.length, enfants: og, donnee: { genre: 'groupe' } as DonneeRef };
    return { id: 'ref', titre: 'Référentiels CMR', description: "Choisissez les objectifs généraux du ministère ou un programme, puis descendez jusqu'aux indicateurs.",
      nbEnfants: programmes.length + 1, enfants: [groupeOg, ...programmes] };
  });

  donnee(n: NoeudExplo) { return n.donnee as DonneeRef | undefined; }

  fige = computed(() => this.ref()?.gel.gel === 'FIGE');
  correction = computed(() => this.ref()?.gel.gel === 'CORRECTION');
  generaux = computed(() => (this.ref()?.objectifs ?? []).filter(o => o.type === 'GENERAL'));

  constructor() { this.charger(); }

  charger() {
    this.api.perfReferentiel().subscribe({ next: r => this.ref.set(r), error: e => this.erreur.set(messageErreur(e)) });
  }

  specifiques(programmeId: string) { return (this.ref()?.objectifs ?? []).filter(o => o.type === 'SPECIFIQUE' && o.details['programmeId'] === programmeId); }
  actionsDe(p: ProgrammeRef, osId: string) { return p.actions.filter(a => a.objectifSpecifiqueId === osId); }
  actionsSansObjectif(p: ProgrammeRef) { return p.actions.filter(a => !a.objectifSpecifiqueId); }
  actionsProgramme(id?: string) { return this.ref()?.programmes.find(p => p.id === id)?.actions ?? []; }
  resultatsDe(actionId: string) { return (this.ref()?.resultats ?? []).filter(r => r.parentId === actionId); }
  indicateursDe(raId: string) { return (this.ref()?.indicateurs ?? []).filter(i => i.parentId === raId); }
  codeObjectif(id: string) { return (this.ref()?.objectifs ?? []).find(o => o.id === id)?.code ?? '—'; }
  ecrireProgramme(p: ProgrammeRef) { return p.droits.ecrire; }

  nouvelObjectif(nature: 'GENERAL' | 'SPECIFIQUE', p?: ProgrammeRef) {
    this.form.set({ type: 'objectifs', nature, titre: nature === 'GENERAL' ? 'Nouvel objectif général' : `Nouvel objectif spécifique · programme ${p!.code}`,
      libelle: '', programmeId: p?.id, actions: [] });
  }
  nouveauResultat(a: ActionRef) { this.form.set({ type: 'resultats', titre: `Nouveau résultat attendu · action ${a.code}`, libelle: '', actionId: a.id }); }
  nouvelIndicateur(ra: ElementRef) {
    this.form.set({ type: 'indicateurs', titre: `Nouvel indicateur · ${ra.code}`, libelle: '', resultatAttenduId: ra.id, format: 'NOMBRE',
      sensSouhaite: 'HAUSSE', periodiciteMesure: 'TRIMESTRIELLE', poids: 1 });
  }

  editer(type: TypeRef, e: ElementRef) {
    const d = e.details;
    if (type === 'objectifs') this.form.set({ type, id: e.id, nature: e.type as any, titre: `Modifier ${e.code}`, libelle: e.libelle,
      programmeId: d['programmeId'], objectifGeneralId: d['objectifGeneralId'] ?? undefined, axePnd: d['axePnd'] ?? undefined, actions: [...(d['actions'] ?? [])] });
    else if (type === 'resultats') this.form.set({ type, id: e.id, titre: `Modifier ${e.code}`, libelle: e.libelle, actionId: e.parentId! });
    else this.form.set({ type, id: e.id, titre: `Modifier ${e.code}`, libelle: e.libelle, resultatAttenduId: e.parentId!,
      descriptionLongue: d['descriptionLongue'], format: d['format'], unite: d['unite'], sensSouhaite: d['sensSouhaite'],
      periodiciteMesure: d['periodiciteMesure'], poids: d['poids'] });
  }

  basculer(f: Formulaire, id: string) {
    f.actions = f.actions?.includes(id) ? f.actions.filter(x => x !== id) : [...(f.actions ?? []), id];
  }

  enregistrer(f: Formulaire) {
    const corps: any = f.type === 'objectifs'
      ? { type: f.nature, code: f.code, libelle: f.libelle, programmeId: f.programmeId, objectifGeneralId: f.objectifGeneralId, actions: f.actions, axePnd: f.axePnd, motifCorrection: f.motifCorrection }
      : f.type === 'resultats' ? { code: f.code, libelle: f.libelle, actionId: f.actionId, motifCorrection: f.motifCorrection }
      : { code: f.code, libelle: f.libelle, descriptionLongue: f.descriptionLongue, format: f.format, unite: f.unite, sensSouhaite: f.sensSouhaite,
          periodiciteMesure: f.periodiciteMesure, poids: f.poids, resultatAttenduId: f.resultatAttenduId, motifCorrection: f.motifCorrection };
    const req: Observable<unknown> = f.id ? this.api.perfModifier(f.type, f.id, corps) : this.api.perfCreer(f.type, corps);
    req.subscribe({ next: () => { this.form.set(null); this.ok('Enregistré en brouillon'); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  transition(type: string, e: ElementRef, action: string, corps: object = {}) {
    this.api.perfTransition(type, e.id, action, corps).subscribe({
      next: () => this.ok(`${e.code} : ${({ soumettre: 'soumis', valider: 'validé', rejeter: 'rejeté', retourner: 'renvoyé pour correction', obsolete: 'rendu obsolète', reactiver: 'réactivé' } as any)[action]}`),
      error: x => this.erreur.set(messageErreur(x))
    });
  }

  avecMotif(type: string, e: ElementRef, action: string) {
    const motif = prompt(action === 'rejeter' ? 'Motif du rejet' : 'Motif du retour pour correction');
    if (motif) this.transition(type, e, action, { motif });
  }

  obsolete(type: string, e: ElementRef) {
    const a = prompt(`Dernière année de validité de ${e.code}`, String(new Date().getFullYear()));
    if (!a || !/^\d{4}$/.test(a)) return;
    const motif = this.correction() ? prompt('Motif de la correction') : undefined;
    if (this.correction() && !motif) return;
    this.transition(type, e, 'obsolete', { anneeFinValidite: Number(a), motif });
  }

  private ok(m: string) { this.erreur.set(null); this.message.set(m); this.charger(); setTimeout(() => this.message.set(null), 4000); }
}
