import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { ActionCmr, Credits, IndicateurCmr, ProgrammeCmr, SyntheseCmr } from '../../core/modeles';
import { LibellePipe, MontantPipe } from '../../shared/format.pipes';

const TYPES = ['AXE_PND', 'MODE_CALCUL', 'METHODE_COLLECTE', 'SOURCE_DONNEES', 'PERIODICITE_COLLECTE', 'RESPONSABLE_COLLECTE'];

/** E-02 · Synthèse de l'élaboration du CMR (ministère) et E-03 · CMR d'un programme, par action. */
@Component({
  selector: 'gar-cmr',
  standalone: true,
  imports: [FormsModule, RouterLink, LibellePipe, MontantPipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        @if (prog()) { <div class="ariane"><a routerLink="/performance/cmr">CMR du ministère</a><span class="sep"></span><span>Programme {{ prog()!.code }}</span></div> }
        <div class="surtitre"><span class="num">{{ prog() ? 'E-03' : 'E-02' }}</span>Cadre de mesure des résultats · campagne {{ campagne() }}</div>
        <h1>{{ prog() ? prog()!.code + ' · ' + prog()!.libelle : 'CMR du ministère' }}</h1>
        <div class="barre-degrade"></div>
        @if (phase(); as c) {
          <div class="sous-titre">Phase : <strong>{{ c.phase | libelle }}</strong> · cibles {{ c.exercice + 1 }} à {{ c.exercice + 3 }}
            {{ c.saisieOuverte ? '· saisie ouverte' : '· saisie fermée' }}</div>
        }
      </div>
      <div class="actions">
        <select [ngModel]="campagne()" (ngModelChange)="changerCampagne($event)" style="width:auto">
          @for (a of annees; track a) { <option [ngValue]="a">Campagne {{ a }}</option> }
        </select>
        @if (phase()?.peutChangerPhase) {
          <select [ngModel]="phase()!.phase" (ngModelChange)="changerPhase($event)" style="width:auto">
            @for (p of phase()!.phases; track p) { <option [value]="p">{{ p | libelle }}</option> }
          </select>
        }
      </div>
    </div>
    @if (message()) { <div class="message succes">{{ message() }}</div> }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    <!-- ===================================================== E-02 -->
    @if (!prog() && synthese(); as s) {
      @if (!s.programmes.length) { <div class="vide">Aucun programme dans votre périmètre.</div> }
      @for (p of s.programmes; track p.id) {
        <div class="cadran">
          <div class="tete">
            <div><span class="type-perf">Programme</span> <a [routerLink]="['/performance/cmr', p.id]"><strong>{{ p.code }} · {{ p.libelle }}</strong></a></div>
            <div class="petit discret">{{ p.nbActions }} actions · {{ p.nbIndicateurs }} indicateurs · cibles complètes {{ p.nbCiblesCompletes }}/{{ p.nbIndicateurs }}
              · compléments {{ p.nbComplementsComplets }}/{{ p.nbIndicateurs }} · cibles validées {{ p.nbActionsValidees }}/{{ p.nbActions }} actions</div>
          </div>
          <div class="corps defilement">
            <table class="tableau">
              <thead><tr><th>Action</th><th>Objectif spécifique</th><th class="num">Indicateurs</th><th class="num">Cibles complètes</th><th class="num">Compléments</th><th>Cibles</th><th>Compléments</th></tr></thead>
              <tbody>
              @for (a of p.actions; track a.id) {
                <tr class="cliquable" [routerLink]="['/performance/cmr', p.id]">
                  <td><strong>{{ a.code }}</strong> {{ a.libelle }}</td><td>{{ a.objectifSpecifique ?? '—' }}</td>
                  <td class="num">{{ a.nbIndicateurs }}</td><td class="num">{{ a.nbCiblesCompletes }}</td><td class="num">{{ a.nbComplementsComplets }}</td>
                  <td><span class="pastille" [class]="a.cibles.etat">{{ a.cibles.etat | libelle }}</span></td>
                  <td><span class="pastille" [class]="a.complements.etat">{{ a.complements.etat | libelle }}</span></td>
                </tr>
              } @empty { <tr><td colspan="7" class="discret">Programme sans action ni indicateur actif.</td></tr> }
              </tbody>
            </table>
          </div>
        </div>
      }
    }

    <!-- ===================================================== E-03 -->
    @if (prog(); as p) {
      <div class="panneau-credits section">
        <strong>Crédits planifiés du programme</strong> (source : {{ p.sourceCredits }}, lus le {{ p.creditsLusLe | date:'d MMM y à HH:mm' }}, jamais recopiés) :
        @for (c of p.credits; track c.exercice) { <span class="nowrap"> {{ c.exercice }} : AE {{ c.aeOuverts | montant }} · CP {{ c.cpOuverts | montant }} ;</span> }
        <button class="btn petit lien" (click)="charger()">Actualiser les crédits</button>
      </div>
      @for (a of p.actions; track a.id) {
        <div class="cadran">
          <div class="tete">
            <div>
              <span class="type-perf">Action</span> <strong>{{ a.code }} · {{ a.libelle }}</strong>
              <div class="petit discret">{{ a.objectifSpecifiqueCode ? a.objectifSpecifiqueCode + ' · ' + a.objectifSpecifique : 'Aucun objectif spécifique rattaché' }}</div>
            </div>
            <div style="display:flex;flex-direction:column;gap:6px;align-items:flex-end">
              <div>Cibles <span class="pastille" [class]="a.cibles.etat">{{ a.cibles.etat | libelle }}</span>
                Compléments <span class="pastille" [class]="a.complements.etat">{{ a.complements.etat | libelle }}</span></div>
              @if (a.cibles.prochaineEtape) { <small class="discret">Étape en attente : {{ a.cibles.prochaineEtape }}</small> }
              @if (a.cibles.motif && a.cibles.etat === 'BROUILLON') { <small class="discret">Cibles renvoyées : « {{ a.cibles.motif }} »</small> }
              @if (a.complements.motif && a.complements.etat === 'BROUILLON') { <small class="discret">Compléments renvoyés : « {{ a.complements.motif }} »</small> }
            </div>
          </div>
          <div class="corps defilement">
            <table class="tableau">
              <thead><tr><th>Indicateur</th><th class="num">Réf. {{ campagne() - 1 }}</th><th class="num">Estim. {{ campagne() }}</th>
                <th class="num">Cible {{ campagne() + 1 }}</th><th class="num">Cible {{ campagne() + 2 }}</th><th class="num">Cible {{ campagne() + 3 }}</th><th></th></tr></thead>
              <tbody class="credits-cmr">
                @for (l of lignesCredits; track l.libelle) {
                  <tr [class.programme]="l.programme">
                    <td>{{ l.libelle }}</td><td></td>
                    @for (an of [0, 1, 2, 3]; track an) {
                      <td class="num nowrap" [title]="'LFI : ' + (montantCredit(l.programme ? p.credits : a.credits, campagne() + an, l.cat, 'Lfi') | montant)">
                        {{ montantCredit(l.programme ? p.credits : a.credits, campagne() + an, l.cat, 'Ouverts') | montant }}</td>
                    }
                    <td></td>
                  </tr>
                }
              </tbody>
              <tbody>
              @for (r of a.resultats; track r.id) {
                <tr><td colspan="7" class="petit discret"><strong>{{ r.code }}</strong> {{ r.libelle }}</td></tr>
                @for (i of r.indicateurs; track i.id) {
                  <tr>
                    <td>{{ i.code }} · {{ i.libelle }} <span class="petit discret">({{ i.unite ?? (i.format | libelle) }}, {{ i.sensSouhaite | libelle }}, poids {{ i.poids }})</span>
                      @if (i.cible.propositionN1 != null) { <br><small class="discret">Proposition du RACTION : {{ i.cible.propositionN1 }} / {{ i.cible.propositionN2 ?? '–' }} / {{ i.cible.propositionN3 ?? '–' }}</small> }
                    </td>
                    @if (edition() === a.id + ':CIBLES') {
                      <td class="num"><input class="saisie-num" type="number" [(ngModel)]="brouillon[i.id].reference" [placeholder]="i.cible.referenceProposee ?? ''"></td>
                      <td class="num"><input class="saisie-num" type="number" [(ngModel)]="brouillon[i.id].estimeeN"></td>
                      <td class="num"><input class="saisie-num" type="number" [(ngModel)]="brouillon[i.id].n1"></td>
                      <td class="num"><input class="saisie-num" type="number" [(ngModel)]="brouillon[i.id].n2"></td>
                      <td class="num"><input class="saisie-num" type="number" [(ngModel)]="brouillon[i.id].n3"></td>
                    } @else {
                      <td class="num">{{ i.cible.reference ?? '–' }}</td><td class="num">{{ i.cible.estimeeN ?? '–' }}</td>
                      <td class="num">{{ i.cible.n1 ?? '–' }}</td><td class="num">{{ i.cible.n2 ?? '–' }}</td><td class="num">{{ i.cible.n3 ?? '–' }}</td>
                    }
                    <td><button class="btn petit lien" (click)="voirComplements(a, i)">Compléments ({{ nbComplements(i) }}/6)</button></td>
                  </tr>
                }
              } @empty { <tr><td colspan="7" class="discret">Aucun résultat attendu ni indicateur actif : à définir dans les Référentiels CMR.</td></tr> }
              </tbody>
            </table>
            <div class="actions" style="margin-top:12px;flex-wrap:wrap">
              @if (p.campagne.saisieOuverte && ciblesModifiables(a)) {
                @if (edition() === a.id + ':CIBLES') {
                  <button class="btn" (click)="enregistrerCibles(a)">{{ a.droits.arbitrerCibles ? "Enregistrer l'arbitrage" : titulaire(a) ? 'Enregistrer les cibles' : 'Enregistrer mes propositions' }}</button>
                  <button class="btn secondaire" (click)="edition.set(null)">Annuler</button>
                } @else { <button class="btn secondaire" (click)="editerCibles(a)">{{ a.droits.arbitrerCibles ? 'Arbitrer les cibles' : titulaire(a) ? 'Saisir les cibles' : 'Proposer des cibles' }}</button> }
              }
              @if (a.droits.soumettreCibles && a.cibles.etat === 'BROUILLON' && p.campagne.saisieOuverte) { <button class="btn" (click)="transition(a, 'CIBLES', 'soumettre')">Soumettre les cibles (contrôle du CPROG)</button> }
              @if (a.droits.validerCibles && a.cibles.prochaineEtape) {
                <button class="btn ok" (click)="transition(a, 'CIBLES', 'valider')">{{ a.cibles.prochaineEtape }}</button>
                <button class="btn secondaire" (click)="motif(a, 'CIBLES', 'rejeter')">Rejeter</button>
              }
              @if (a.droits.saisirComplements && a.complements.etat === 'BROUILLON' && p.campagne.saisieOuverte) { <button class="btn secondaire" (click)="transition(a, 'COMPLEMENTS', 'soumettre')">Soumettre les compléments au RPROG</button> }
              @if (a.droits.validerComplements && a.complements.prochaineEtape) {
                <button class="btn ok" (click)="transition(a, 'COMPLEMENTS', 'valider')">Valider les compléments</button>
                <button class="btn secondaire" (click)="motif(a, 'COMPLEMENTS', 'rejeter')">Rejeter</button>
              }
              @if (a.droits.retourner) {
                @if (a.cibles.etat !== 'BROUILLON') { <button class="btn lien" (click)="motif(a, 'CIBLES', 'retourner')">Retour des cibles pour correction</button> }
                @if (a.complements.etat !== 'BROUILLON') { <button class="btn lien" (click)="motif(a, 'COMPLEMENTS', 'retourner')">Retour des compléments</button> }
              }
            </div>
          </div>
        </div>
      }
    }
  </div>

  @if (comp(); as c) {
    <div class="voile" (click)="comp.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <button class="fermer" (click)="comp.set(null)">×</button>
        <h2>Compléments · {{ c.i.code }}</h2>
        <p class="discret">{{ c.i.libelle }} — exercice {{ campagne() }}</p>
        @for (t of types; track t) {
          <div class="champ"><label>{{ t | libelle }}</label>
            <textarea rows="2" [(ngModel)]="c.valeurs[t]" [disabled]="!c.modifiable"></textarea></div>
        }
        <div class="actions">
          @if (c.modifiable) { <button class="btn" (click)="enregistrerComplements(c)">Enregistrer</button> }
          <button class="btn secondaire" (click)="comp.set(null)">Fermer</button>
        </div>
      </div>
    </div>
  }`
})
export class CmrComponent {
  /** Crédits affichés au-dessus des cibles, alignés sur les exercices, pour garder des cibles cohérentes avec les moyens programmés. */
  lignesCredits = [
    { libelle: "AE de l'action", cat: 'ae', programme: false }, { libelle: "CP de l'action", cat: 'cp', programme: false },
    { libelle: 'AE du programme', cat: 'ae', programme: true }, { libelle: 'CP du programme', cat: 'cp', programme: true },
  ];
  montantCredit(l: Credits[], exercice: number, cat: string, quoi: 'Lfi' | 'Ouverts'): number | null {
    const c = l.find(x => x.exercice === exercice) as unknown as Record<string, number> | undefined;
    return c ? c[cat + quoi] : null;
  }

  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  types = TYPES;
  annees: number[] = [];
  campagne = signal(new Date().getFullYear());
  synthese = signal<SyntheseCmr | null>(null);
  prog = signal<ProgrammeCmr | null>(null);
  phase = signal<SyntheseCmr['campagne'] | null>(null);
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  edition = signal<string | null>(null);
  comp = signal<{ a: ActionCmr; i: IndicateurCmr; valeurs: Record<string, string>; modifiable: boolean } | null>(null);
  brouillon: Record<string, any> = {};
  private programmeId: string | null = null;

  constructor() {
    const an = new Date().getFullYear();
    this.annees = [an + 1, an, an - 1, an - 2];
    this.route.paramMap.subscribe(m => { this.programmeId = m.get('programmeId'); this.charger(); });
  }

  charger() {
    this.erreur.set(null);
    if (this.programmeId) {
      this.synthese.set(null);
      this.api.perfCmrProgramme(this.programmeId, this.campagne()).subscribe({
        next: p => { this.prog.set(p); this.phase.set(p.campagne); }, error: e => this.erreur.set(messageErreur(e)) });
    } else {
      this.prog.set(null);
      this.api.perfCmr(this.campagne()).subscribe({ next: s => { this.synthese.set(s); this.phase.set(s.campagne); }, error: e => this.erreur.set(messageErreur(e)) });
    }
  }

  changerCampagne(a: number) { this.campagne.set(a); this.edition.set(null); this.charger(); }

  changerPhase(phase: string) {
    this.api.perfChangerPhase(this.campagne(), phase).subscribe({ next: () => this.ok('Phase de la campagne modifiée (instantané du CMR conservé)'), error: e => this.erreur.set(messageErreur(e)) });
  }

  editerCibles(a: ActionCmr) {
    this.brouillon = {};
    for (const r of a.resultats) for (const i of r.indicateurs) {
      const c = i.cible;
      this.brouillon[i.id] = this.titulaire(a)
        ? { reference: c.reference ?? c.referenceProposee, estimeeN: c.estimeeN, n1: c.n1 ?? c.propositionN1, n2: c.n2 ?? c.propositionN2, n3: c.n3 ?? c.propositionN3 }
        : { reference: c.reference, estimeeN: c.estimeeN, n1: c.propositionN1, n2: c.propositionN2, n3: c.propositionN3 };
    }
    this.edition.set(a.id + ':CIBLES');
  }

  /** Cibles retenues : préparation en brouillon (CEP, RPROG) ou arbitrage du RPROG après contrôle du CPROG. */
  titulaire(a: ActionCmr) { return a.droits.arbitrerCibles || (a.droits.saisirCibles && a.cibles.etat === 'BROUILLON'); }
  ciblesModifiables(a: ActionCmr) { return a.droits.arbitrerCibles || (a.cibles.etat === 'BROUILLON' && (a.droits.saisirCibles || a.droits.proposerCibles)); }

  enregistrerCibles(a: ActionCmr) {
    const lignes = Object.entries(this.brouillon).map(([indicateurId, v]) => ({ indicateurId, ...v }));
    this.api.perfCibles(a.id, this.campagne(), lignes).subscribe({ next: () => { this.edition.set(null); this.ok(a.droits.arbitrerCibles ? 'Arbitrage enregistré' : 'Cibles enregistrées en brouillon'); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  nbComplements(i: IndicateurCmr) { return Object.keys(i.complements ?? {}).length; }

  voirComplements(a: ActionCmr, i: IndicateurCmr) {
    const modifiable = !!this.prog()?.campagne.saisieOuverte && a.droits.saisirComplements && (a.complements.etat === 'BROUILLON' || a.complements.etat === 'VALIDE');
    this.comp.set({ a, i, valeurs: { ...i.complements }, modifiable });
  }

  enregistrerComplements(c: { a: ActionCmr; i: IndicateurCmr; valeurs: Record<string, string> }) {
    const lignes = TYPES.map(type => ({ indicateurId: c.i.id, type, texte: c.valeurs[type] ?? '' }));
    this.api.perfComplements(c.a.id, this.campagne(), lignes).subscribe({ next: () => { this.comp.set(null); this.ok('Compléments enregistrés'); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  transition(a: ActionCmr, objet: string, quoi: string, motif?: string) {
    this.api.perfTransitionCmr(a.id, objet, quoi, this.campagne(), motif).subscribe({
      next: e => this.ok(`${a.code} · ${objet === 'CIBLES' ? 'cibles' : 'compléments'} : ${e.etat.toLowerCase()}`), error: x => this.erreur.set(messageErreur(x)) });
  }

  motif(a: ActionCmr, objet: string, quoi: string) {
    const m = prompt(quoi === 'rejeter' ? 'Motif du rejet' : 'Motif du retour pour correction');
    if (m) this.transition(a, objet, quoi, m);
  }

  private ok(m: string) { this.message.set(m); this.charger(); setTimeout(() => this.message.set(null), 4000); }
}
