import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { DecaissementsVue, DecaissementVue, LigneBudgetSaisie } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe, MontantPipe } from '../../shared/format.pipes';
import { PiecesComponent } from '../../shared/pieces.component';
import { DeblocageComponent } from '../../shared/deblocage.component';
import { ValidationsHistoComponent } from '../../shared/validations-histo.component';

interface Brouillon { id: string | null; ligneBudgetId: string; montantEngage: number; montantLiquide: number; montantPaye: number; referenceComptable: string; commentaire: string; }

/** Saisie des décaissements de la période par l'agent financier, ligne budgétaire par ligne budgétaire. */
@Component({
  selector: 'seap-saisie-decaissement',
  standalone: true,
  imports: [FormsModule, RouterLink, MontantPipe, LibellePipe, PiecesComponent, ValidationsHistoComponent, DeblocageComponent],
  template: `
  <div class="page">
    <div class="ariane"><a routerLink="/saisies">Mes saisies</a><span class="sep"></span><span>Décaissement</span></div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (succes()) { <div class="message succes">{{ succes() }}</div> }
    @if (v(); as d) {
      <div class="entete-page">
        <div>
          <div class="surtitre"><span class="num">06</span>Décaissement · {{ d.periode }}</div>
          <h1>{{ d.noeud }}</h1>
          <div class="barre-degrade"></div>
          <div class="sous-titre">Montants de la période en {{ d.devise }}. Le consommé retenu pour le TCB est le montant payé (paramétrable).</div>
        </div>
      </div>
      <seap-deblocage [d]="d.deblocage" />
      @if (!d.lignes.length) { <div class="message attention">Aucune ligne budgétaire n'est définie pour cet élément : demandez au responsable de la planifier.</div> }

      @for (l of d.lignes; track l.id) {
        <div class="ligne-budget">
          <div class="tete">
            <div><h3>{{ l.libelle }}</h3><small class="discret">{{ l.sourceFinancement }}</small></div>
            <div class="droite petit">
              Budget de référence <strong>{{ l.montantReference | montant:true }}</strong><br>
              Payé avant cette période {{ l.payeCumulAvant | montant:true }} · disponible <strong>{{ l.montantReference - l.payeCumulAvant - paiementBrouillon(l.id) | montant:true }}</strong>
            </div>
          </div>
          @for (dec of declarationsDe(l); track dec.id) {
            <div class="decl">
              <div class="petit"><span class="pastille" [class]="dec.statut">{{ dec.statut | libelle }}</span> engagé {{ dec.montantEngage | montant:true }} · liquidé {{ dec.montantLiquide | montant:true }} · payé <strong>{{ dec.montantPaye | montant:true }}</strong>
                @if (dec.referenceComptable) { · réf. {{ dec.referenceComptable }} } · {{ dec.agent }}</div>
              <seap-pieces [pieces]="dec.pieces" objetType="DECAISSEMENT" [objetId]="dec.id" [modifiable]="dec.modifiable" (change)="charger()" />
              <seap-validations-histo [validations]="dec.validations" />
              @if (dec.modifiable) {
                <div class="actions">
                  <button class="btn petit secondaire" (click)="editer(dec)">Modifier</button>
                  <button class="btn petit" (click)="soumettre(dec)">Soumettre</button>
                  <button class="btn petit lien" (click)="supprimer(dec)">Supprimer</button>
                </div>
              }
            </div>
          }
          @if (brouillons[l.id]; as b) {
            <div class="grille-form formulaire">
              <div class="champ"><label>Engagé</label><input type="number" min="0" [(ngModel)]="b.montantEngage"></div>
              <div class="champ"><label>Liquidé</label><input type="number" min="0" [(ngModel)]="b.montantLiquide"></div>
              <div class="champ"><label>Payé</label><input type="number" min="0" [(ngModel)]="b.montantPaye"></div>
              <div class="champ"><label>Référence comptable</label><input [(ngModel)]="b.referenceComptable" placeholder="mandat, OP…"></div>
              <div class="champ" style="grid-column: 1 / -1"><label>Commentaire</label><input [(ngModel)]="b.commentaire"></div>
              @if (b.montantPaye > b.montantLiquide || b.montantLiquide > b.montantEngage) { <div class="message attention" style="grid-column: 1 / -1">Attendu : payé ≤ liquidé ≤ engagé.</div> }
              <div class="actions" style="grid-column: 1 / -1">
                <button class="btn secondaire" (click)="enregistrer(l, false)" [disabled]="occupe()">Enregistrer le brouillon</button>
                <button class="btn fleche" (click)="enregistrer(l, true)" [disabled]="occupe()">Enregistrer et soumettre </button>
                <button class="btn lien" (click)="annuler(l)">Annuler</button>
              </div>
            </div>
          } @else {
            <button class="btn petit secondaire" (click)="nouveau(l)">+ Déclarer un décaissement</button>
          }
        </div>
      }
    }
  </div>`,
  styles: [`
    .ligne-budget { border-top: 1px solid var(--filet-fort); padding: 18px 0 22px; }
    .tete { display: flex; justify-content: space-between; gap: 16px; flex-wrap: wrap; margin-bottom: 10px; }
    .decl { background: var(--surface); padding: 12px 14px; margin-bottom: 10px; }
    .formulaire { background: var(--surface); padding: 14px; margin-top: 8px; }
  `]
})
export class SaisieDecaissementComponent {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  private session = inject(SessionService);
  v = signal<DecaissementsVue | null>(null);
  erreur = signal<string | null>(null);
  succes = signal<string | null>(null);
  occupe = signal(false);
  brouillons: Record<string, Brouillon> = {};
  private noeudId = this.route.snapshot.paramMap.get('noeudId')!;

  constructor() { effect(() => { this.session.periodeId(); this.charger(); }); }

  charger() {
    this.api.decaissements(this.noeudId, this.session.periodeId()).subscribe({ next: d => this.v.set(d), error: e => this.erreur.set(messageErreur(e)) });
  }

  declarationsDe(l: LigneBudgetSaisie) { return (this.v()?.declarations ?? []).filter(d => d.ligneBudgetId === l.id); }

  nouveau(l: LigneBudgetSaisie) {
    this.brouillons[l.id] = { id: null, ligneBudgetId: l.id, montantEngage: 0, montantLiquide: 0, montantPaye: 0, referenceComptable: '', commentaire: '' };
  }
  editer(d: DecaissementVue) {
    this.brouillons[d.ligneBudgetId] = { id: d.id, ligneBudgetId: d.ligneBudgetId, montantEngage: d.montantEngage, montantLiquide: d.montantLiquide,
      montantPaye: d.montantPaye, referenceComptable: d.referenceComptable ?? '', commentaire: d.commentaire ?? '' };
  }
  paiementBrouillon(id: string) { return Number(this.brouillons[id]?.montantPaye) || 0; }
  annuler(l: LigneBudgetSaisie) { delete this.brouillons[l.id]; }

  enregistrer(l: LigneBudgetSaisie, soumettre: boolean) {
    const d = this.v(); const b = this.brouillons[l.id]; if (!d || !b) return;
    this.occupe.set(true); this.erreur.set(null); this.succes.set(null);
    const avant = new Set(d.declarations.map(x => x.id));
    this.api.enregistrerDecaissement({ ...b, noeudId: d.noeudId, periodeId: d.periodeId }).subscribe({
      next: r => {
        delete this.brouillons[l.id];
        const cree = b.id ?? r.declarations.find(x => !avant.has(x.id) && x.ligneBudgetId === l.id)?.id;
        if (soumettre && cree) {
          this.api.soumettreDecaissement(cree).subscribe({
            next: s => { this.v.set(s); this.occupe.set(false); this.succes.set('Décaissement soumis au circuit de validation.'); },
            error: e => { this.v.set(r); this.occupe.set(false); this.erreur.set(messageErreur(e)); }
          });
        } else { this.v.set(r); this.occupe.set(false); this.succes.set('Brouillon enregistré.'); }
      },
      error: e => { this.occupe.set(false); this.erreur.set(messageErreur(e)); }
    });
  }

  soumettre(dec: DecaissementVue) {
    this.api.soumettreDecaissement(dec.id).subscribe({ next: s => { this.v.set(s); this.succes.set('Décaissement soumis.'); }, error: e => this.erreur.set(messageErreur(e)) });
  }
  supprimer(dec: DecaissementVue) {
    this.api.supprimerDecaissement(dec.id).subscribe({ next: () => this.charger(), error: e => this.erreur.set(messageErreur(e)) });
  }
}
