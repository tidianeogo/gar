import { Component, computed, inject, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { ActionSuivi, Axe, ProgrammeRef, SuiviProgramme, Versions } from '../../core/modeles';
import { LibellePipe, MontantPipe, PctPipe } from '../../shared/format.pipes';

/** E-PERF-04 · Suivi de la performance (CIR-05) : réalisé du trimestre clos, prévisionnel réajusté, justification des écarts, appréciation. */
@Component({
  selector: 'gar-suivi-perf',
  standalone: true,
  imports: [FormsModule, NgTemplateOutlet, LibellePipe, MontantPipe, PctPipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">E-PERF-04</span>Suivi infra-annuel · exercice {{ exercice() }}</div>
        <h1>Suivi de la performance</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Valeurs cumulées depuis le début de l'exercice. Les réalisés des trimestres clos sont figés ; l'exécution budgétaire provient des décaissements validés.</div>
      </div>
      <div class="actions" style="flex-wrap:wrap">
        <select [ngModel]="programmeId()" (ngModelChange)="choisirProgramme($event)" style="width:auto">
          @for (p of programmes(); track p.id) { <option [value]="p.id">Programme {{ p.code }}</option> }
        </select>
        <select [ngModel]="version()" (ngModelChange)="version.set($event); charger()" style="width:auto">
          @for (v of versions()?.versions ?? []; track v.numero) { <option [ngValue]="v.numero">{{ v.libelle }}{{ v.statut === 'CLOTUREE' ? ' (clôturée)' : '' }}</option> }
        </select>
        @if (versions()?.peutCloturer) { <button class="btn secondaire" (click)="cloturerVersion()">Clôturer V4 (CPROG)</button> }
        @if (versions()?.peutOuvrir) { <button class="btn secondaire" (click)="ouvrirVersion()">Ouvrir {{ versions()!.prochaine }}</button> }
      </div>
    </div>
    @if (message()) { <div class="message succes">{{ message() }}</div> }
    @if (avertissements().length) { <div class="message attention">@for (a of avertissements(); track a) { <div>{{ a }}</div> }</div> }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (versions(); as v) {
      @if (!v.versions.length) { <div class="vide">Aucune version de suivi ouverte pour ce programme sur l'exercice {{ exercice() }}. Le RPROG ouvre V0 en janvier, une fois le CMR de la campagne {{ exercice() - 1 }} passé en version LFI.</div> }
      @if (v.prochaine && v.conditions.length) {
        <div class="message attention"><strong>Ouverture de {{ v.prochaine }} pas encore possible :</strong>
          <ul style="margin:4px 0 0 18px">@for (c of v.conditions; track c) { <li>{{ c }}</li> }</ul></div>
      }
    }

    @if (suivi(); as s) {
      <div class="onglets">
        @for (a of s.actions; track a.id) {
          <button [class.actif]="a.id === actionId()" (click)="actionId.set(a.id)">{{ a.code }}
            @if (a.etat) { <span class="pastille" [class]="a.etat.etat" style="margin-left:6px">{{ a.etat.etat | libelle }}</span> }</button>
        }
      </div>
      @if (action(); as a) {
        <h2 style="margin-bottom:6px">{{ a.code }} · {{ a.libelle }}</h2>
        <p class="discret">{{ s.version?.libelle }}{{ s.versionOuverte ? '' : ' · version clôturée, lecture seule' }}
          @if (a.etat?.motif && a.etat?.etat === 'BROUILLON') { · renvoyé : « {{ a.etat!.motif }} » }</p>

        @if (a.appreciation; as ap) {
          <div class="section">
            <h3>Appréciation de la performance · T{{ ap.trimestre }} <span class="petit discret">(deux axes ; le rythme d'exécution est donné en contexte)</span></h3>
            <div class="triangle">
              <div><div class="axe">Efficacité</div><ng-container *ngTemplateOutlet="axe; context: { $implicit: ap.efficacite }"></ng-container></div>
              <div><div class="axe">Efficience</div><ng-container *ngTemplateOutlet="axe; context: { $implicit: ap.efficience }"></ng-container></div>
              <div><div class="axe">Rythme d'exécution <small class="discret">(contexte)</small></div><div class="petit">{{ ap.rythmeExecution.explication }}</div></div>
            </div>
            <p class="petit discret" style="margin-top:6px">Teff retenu {{ ap.tauxEfficacite | pct }} (brut {{ ap.tauxEfficaciteBrut | pct }}, chaque indicateur plafonné à 100 %) · Tfin {{ ap.tauxFinancier | pct }} ({{ ap.baseFinanciere }} ;
              AE {{ ap.tauxFinancierAe | pct }}, CP {{ ap.tauxFinancierCp | pct }}) · indice d'efficience {{ ap.indiceEfficience ?? '–' }}
              · Δ = Teff − Tfin : {{ ap.ecartCoherence ?? '–' }} points</p>
          </div>
        }

        <div class="section defilement">
          <h3>Indicateurs</h3>
          <table class="tableau">
            <thead><tr><th>Indicateur</th><th class="num">Réf.</th><th class="num">Objectif PAP</th>
              @for (t of [1,2,3,4]; track t) { <th class="num">T{{ t }}</th> }<th>Justification de l'écart</th></tr></thead>
            <tbody>
            @for (i of a.indicateurs; track i.id) {
              <tr>
                <td>{{ i.code }} · {{ i.libelle }}<br><small class="discret">{{ i.unite ?? (i.format | libelle) }} · {{ i.sensSouhaite | libelle }} · {{ i.periodiciteMesure | libelle }} · poids {{ i.poids }}</small></td>
                <td class="num">{{ i.reference ?? '–' }}</td>
                <td class="num"><strong>{{ i.objectifPap ?? '–' }}</strong></td>
                @for (t of i.trimestres; track t.trimestre) {
                  <td class="num" [class.fige]="t.fige">
                    @if (t.realiseModifiable) { <input class="saisie-num" type="number" [(ngModel)]="saisie[i.id + ':' + t.trimestre].realise" title="Réalisé cumulé"> <br> }
                    @else if (t.realise != null) {
                      <span class="pastille" [class]="couleurTeff(t.tauxEfficacite)" [title]="'Réalisé cumulé · Teff ' + (t.tauxEfficacite | pct)">{{ t.realise }}</span><br>
                    }
                    @if (t.prevuModifiable) { <input class="saisie-num" type="number" [(ngModel)]="saisie[i.id + ':' + t.trimestre].prevu" title="Prévisionnel cumulé"> }
                    @else { <small class="discret" title="Prévisionnel cumulé">prév. {{ t.prevu ?? '–' }}</small> }
                  </td>
                }
                <td style="min-width:200px">
                  @if (a.peutSaisir && s.version && s.version.numero >= 1) {
                    <textarea rows="2" [(ngModel)]="commentaires[i.id]" [placeholder]="i.justificationRequise ? 'Obligatoire : réalisé en deçà de la cible (PERF-08)' : ''"></textarea>
                  } @else { <span class="petit">{{ i.commentaireEcart ?? '' }}</span> }
                </td>
              </tr>
            } @empty { <tr><td colspan="8" class="discret">Aucun indicateur actif pour cette action.</td></tr> }
            </tbody>
          </table>
        </div>

        <div class="section defilement">
          <h3>Exécution budgétaire</h3>
          <div class="panneau-credits"><strong>Crédits de l'action</strong> · AE : LFI {{ a.credits.aeLfi | montant }}, ouvertes {{ a.credits.aeOuverts | montant }}
            · CP : LFI {{ a.credits.cpLfi | montant }}, ouverts {{ a.credits.cpOuverts | montant }}</div>
          <table class="tableau">
            <thead><tr><th></th>@for (b of a.budget; track b.trimestre) { <th class="num">T{{ b.trimestre }}</th> }</tr></thead>
            <tbody>
              <tr><td>AE · prévisionnel cumulé</td>@for (b of a.budget; track b.trimestre) { <td class="num">
                @if (b.prevuModifiable) { <input class="saisie-num" type="number" [(ngModel)]="budget['AE' + b.trimestre]"> } @else { {{ b.prevuAe | montant }} }</td> }</tr>
              <tr><td>AE engagées (cumul)</td>@for (b of a.budget; track b.trimestre) { <td class="num fige">{{ b.execution?.aeEngagees | montant }}</td> }</tr>
              <tr><td>CP · prévisionnel cumulé</td>@for (b of a.budget; track b.trimestre) { <td class="num">
                @if (b.prevuModifiable) { <input class="saisie-num" type="number" [(ngModel)]="budget['CP' + b.trimestre]"> } @else { {{ b.prevuCp | montant }} }</td> }</tr>
              <tr><td>CP consommés (cumul)</td>@for (b of a.budget; track b.trimestre) { <td class="num fige">{{ b.execution?.consomme | montant }}</td> }</tr>
              <tr><td>Avancement physique pondéré des activités</td>@for (b of a.budget; track b.trimestre) { <td class="num fige">{{ b.execution?.app | pct }}</td> }</tr>
            </tbody>
          </table>
          <p class="petit discret">Les AE engagées et CP consommés proviennent des déclarations de décaissement validées (non modifiables ici, PERF-05). Le prévisionnel AE (resp. CP) cumulé T4 doit égaler les AE (resp. CP) votées en LFI en V0 (PERF-02) et ne peut excéder les AE (resp. CP) ouvertes de V1 à V3 (PERF-03).</p>
        </div>

        <div class="actions" style="flex-wrap:wrap">
          @if (a.peutSaisir) {
            <button class="btn secondaire" (click)="enregistrer(a)">Enregistrer</button>
            <button class="btn" (click)="enregistrer(a, true)">Enregistrer et soumettre</button>
          }
          @if (a.etat?.prochaineEtape && !a.peutValider) { <span class="petit discret">Étape en attente : {{ a.etat!.prochaineEtape }}</span> }
          @if (a.peutValider && a.etat?.prochaineEtape) {
            <button class="btn ok" (click)="transition(a, 'valider')">{{ a.etat!.prochaineEtape }}</button>
            <button class="btn secondaire" (click)="motif(a, 'rejeter')">Rejeter</button>
          }
          @if (a.peutRetourner && a.etat && a.etat.etat !== 'BROUILLON') { <button class="btn lien" (click)="motif(a, 'retourner')">Retour pour correction</button> }
        </div>
      }
    }
  </div>

  <ng-template #axe let-x>
    <span class="pastille" [class]="x.statut ?? ''">{{ x.statut ? (x.statut | libelle) : 'Non apprécié' }}</span>
    <div class="petit discret" style="margin-top:6px">{{ x.explication }}</div>
  </ng-template>`
})
export class SuiviPerfComponent {
  /** Teff d'un indicateur : vert à partir de 100 %, orange entre 80 et 100 %, rouge en dessous (seuils par défaut). */
  couleurTeff(t: number | null) { return t == null ? '' : t >= 100 ? 'VERT' : t >= 80 ? 'ORANGE' : 'ROUGE'; }

  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  exercice = signal(new Date().getFullYear());
  programmes = signal<ProgrammeRef[]>([]);
  programmeId = signal<string | null>(null);
  versions = signal<Versions | null>(null);
  version = signal<number | null>(null);
  suivi = signal<SuiviProgramme | null>(null);
  actionId = signal<string | null>(null);
  action = computed(() => this.suivi()?.actions.find(a => a.id === this.actionId()) ?? this.suivi()?.actions[0] ?? null);
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  avertissements = signal<string[]>([]);
  saisie: Record<string, { prevu: number | null; realise: number | null }> = {};
  commentaires: Record<string, string | null> = {};
  budget: Record<string, number | null> = {};

  constructor() {
    this.api.perfReferentiel().subscribe({
      next: r => {
        this.programmes.set(r.programmes);
        const demande = this.route.snapshot.queryParamMap.get('programme');
        this.programmeId.set(demande ?? r.programmes[0]?.id ?? null);
        this.chargerVersions();
      }, error: e => this.erreur.set(messageErreur(e))
    });
  }

  chargerVersions() {
    const p = this.programmeId();
    if (!p) return;
    this.api.perfVersions(p, this.exercice()).subscribe({
      next: v => { this.versions.set(v); this.version.set(v.courante); this.charger(); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  choisirProgramme(id: string) {
    this.programmeId.set(id); this.actionId.set(null);
    this.router.navigate([], { queryParams: { programme: id }, replaceUrl: true });
    this.chargerVersions();
  }

  charger() {
    const p = this.programmeId();
    if (!p || this.version() == null) { this.suivi.set(null); return; }
    this.api.perfSuivi(p, this.exercice(), this.version()).subscribe({
      next: s => { this.suivi.set(s); this.preparer(s); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  private preparer(s: SuiviProgramme) {
    this.saisie = {}; this.commentaires = {}; this.budget = {};
    for (const a of s.actions) {
      for (const i of a.indicateurs) {
        for (const t of i.trimestres) this.saisie[i.id + ':' + t.trimestre] = { prevu: t.prevu, realise: t.realise };
        this.commentaires[i.id] = i.commentaireEcart;
      }
      for (const b of a.budget) { this.budget['AE' + b.trimestre] = b.prevuAe; this.budget['CP' + b.trimestre] = b.prevuCp; }
    }
  }

  enregistrer(a: ActionSuivi, soumettre = false) {
    const k = this.suivi()?.version?.numero ?? 0;
    const indicateurs = a.indicateurs.flatMap(i => i.trimestres
      .filter(t => t.prevuModifiable || t.realiseModifiable || (t.trimestre === k && k >= 1))
      .map(t => {
        const v = this.saisie[i.id + ':' + t.trimestre];
        return { indicateurId: i.id, trimestre: t.trimestre, prevu: v.prevu, realise: v.realise,
          commentaireEcart: t.trimestre === k ? this.commentaires[i.id] : null };
      }));
    const budget = a.budget.filter(b => b.prevuModifiable).flatMap(b => ['AE', 'CP'].map(c => ({ trimestre: b.trimestre, categorie: c, montant: this.budget[c + b.trimestre] ?? null })));
    this.api.perfSaisirSuivi(a.id, this.exercice(), { indicateurs, budget }).subscribe({
      next: () => soumettre ? this.transition(a, 'soumettre') : this.ok('Suivi enregistré'),
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  transition(a: ActionSuivi, quoi: string, motif?: string) {
    this.api.perfTransitionSuivi(a.id, quoi, this.exercice(), motif).subscribe({
      next: r => this.ok(`${a.code} : suivi ${(r.etat?.etat ?? '').toLowerCase()}`), error: e => this.erreur.set(messageErreur(e)) });
  }

  motif(a: ActionSuivi, quoi: string) {
    const m = prompt(quoi === 'rejeter' ? 'Motif du rejet' : 'Motif du retour pour correction');
    if (m) this.transition(a, quoi, m);
  }

  cloturerVersion() {
    if (!confirm('Clôturer V4 ? La mesure de performance de l\'exercice sera historisée et passera en lecture seule pour ce programme.')) return;
    this.api.perfCloturerVersion(this.programmeId()!, this.exercice()).subscribe({
      next: r => { this.avertissements.set(r.avertissements); this.ok(`${r.version.libelle} clôturée`); this.chargerVersions(); },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  ouvrirVersion() {
    if (!confirm(`Ouvrir ${this.versions()?.prochaine} ? La version courante du programme sera clôturée et historisée.`)) return;
    this.api.perfOuvrirVersion(this.programmeId()!, this.exercice()).subscribe({
      next: r => { this.avertissements.set(r.avertissements); this.ok(`${r.version.libelle} ouverte`); this.chargerVersions(); },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  private ok(m: string) { this.erreur.set(null); this.message.set(m); this.charger(); setTimeout(() => this.message.set(null), 4000); }
}
