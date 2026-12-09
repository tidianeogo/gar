import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { ActionRef, ElementRef, ProgrammeRef, ReferentielPerf } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';
import { Observable } from 'rxjs';

type TypeRef = 'objectifs' | 'resultats' | 'indicateurs';
interface Formulaire {
  type: TypeRef; id?: string; nature?: 'GENERAL' | 'SPECIFIQUE'; titre: string;
  code?: string; libelle: string; programmeId?: string; objectifGeneralId?: string; actions?: string[]; actionId?: string;
  resultatAttenduId?: string; descriptionLongue?: string; format?: string; unite?: string; sensSouhaite?: string;
  periodiciteMesure?: string; poids?: number; axePnd?: string; motifCorrection?: string;
}

/** E-PERF-01 · Référentiels CMR : objectif général › programme › objectif spécifique › action › résultat attendu › indicateur. */
@Component({
  selector: 'gar-referentiel-perf',
  standalone: true,
  imports: [FormsModule, LibellePipe, NgTemplateOutlet],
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
        <label style="display:flex;gap:6px;align-items:center;font-weight:400"><input type="checkbox" style="width:auto" [(ngModel)]="voirObsoletes"> Voir les obsolètes</label>
        @if (ref()?.droitsMinistere?.ecrire && !fige()) { <button class="btn" (click)="nouvelObjectif('GENERAL')">Objectif général</button> }
      </div>
    </div>
    @if (ref(); as r) {
      <div class="message" [class.attention]="r.gel.gel !== 'LIBRE'"><strong>{{ r.gel.gel === 'LIBRE' ? 'Référentiel modifiable' : r.gel.gel === 'CORRECTION' ? 'Correction encadrée' : 'Référentiel figé' }}</strong> · {{ r.gel.explication }}</div>
    }
    <p class="petit discret">Circuits : objectifs spécifiques, résultats attendus et indicateurs saisis par programme (CIR-01) ; objectifs généraux saisis au niveau du ministère par la CEP ou le contrôle de gestion et rattachés à un axe du PND (CIR-02). La validation revient au CPROG.</p>
    @if (message()) { <div class="message succes">{{ message() }}</div> }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    @if (ref(); as r) {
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
    }
  </div>

  <ng-template #ligne let-e let-type="type" let-sigle="sigle" let-detail="detail">
    @if (voirObsoletes || e.statut !== 'OBSOLETE') {
    <div class="ligne-perf" [class.obsolete]="e.statut === 'OBSOLETE'">
      <span class="type-perf">{{ sigle }}</span>
      <span class="code">{{ e.code }}</span>
      <span class="lib">{{ e.libelle }}@if (detail) { <br><small class="discret">{{ detail }}</small> }
        @if (e.motif && e.etat === 'BROUILLON') { <br><small class="discret">Renvoyé : « {{ e.motif }} »</small> }</span>
      <span class="pastille" [class]="e.statut === 'OBSOLETE' ? 'OBSOLETE' : e.etat">{{ e.statut === 'OBSOLETE' ? 'Obsolète après ' + e.anneeFinValidite : (e.etat | libelle) }}</span>
      <span class="outils">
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
      </span>
    </div>
    }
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
  }`
})
export class ReferentielPerfComponent {
  private api = inject(ApiService);
  ref = signal<ReferentielPerf | null>(null);
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  form = signal<Formulaire | null>(null);
  voirObsoletes = false;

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
