import { Observable } from 'rxjs';
import { DatePipe } from '@angular/common';
import { Component, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { LivrableVue, LivrablesNoeud } from '../../core/modeles';
import { DeblocageComponent } from '../../shared/deblocage.component';
import { LibellePipe, PctPipe } from '../../shared/format.pipes';
import { PiecesComponent } from '../../shared/pieces.component';
import { ValidationsHistoComponent } from '../../shared/validations-histo.component';

interface LivrableEdit {
  id: string | null; code: string; libelle: string; description: string; typeLivrable: string; poids: number | null;
  echeance: string | null; conditionnePaiement: boolean; preuveRequise: boolean;
}

/** Onglet « Livrables » d'un nœud : définition pondérée, soumission avec preuve, validation, déblocage des paiements. */
@Component({
  selector: 'seap-livrables-noeud',
  standalone: true,
  imports: [FormsModule, DatePipe, PctPipe, LibellePipe, PiecesComponent, ValidationsHistoComponent, DeblocageComponent],
  template: `
  @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
  @if (info()) { <div class="message succes">{{ info() }}</div> }
  @if (l(); as l) {
    <seap-deblocage [d]="l.deblocage" />
    <div class="petit discret" style="margin-bottom:8px">Somme des poids : <strong [class.alerte]="l.sommePoids > 100">{{ l.sommePoids | pct:1 }}</strong> sur 100 %.
      Les livrables conditionnant les paiements débloquent le budget au prorata de leur poids une fois validés.</div>
    <table class="tableau">
      <thead><tr><th>Livrable</th><th class="num">Poids</th><th>Échéance</th><th>Statut</th><th>Paiement</th><th></th></tr></thead>
      <tbody>
        @for (v of l.livrables; track v.id) {
          <tr>
            <td>@if (v.code) { <span class="discret">{{ v.code }} · </span> }{{ v.libelle }}@if (v.typeLivrable) { <br><small class="discret">{{ v.typeLivrable | libelle }}</small> }</td>
            <td class="num">{{ v.poids | pct:1 }}</td>
            <td class="nowrap">{{ v.echeance ? (v.echeance | date:'d MMM y') : '–' }}</td>
            <td><span class="pastille" [class]="v.enRetard ? 'RETARD' : v.statut">{{ v.enRetard ? 'En retard' : (v.statut | libelle) }}</span></td>
            <td class="petit">{{ v.conditionnePaiement ? 'Conditionne' : '–' }}</td>
            <td class="nowrap"><button class="btn lien petit" (click)="basculer(v)">{{ ouvert() === v.id ? 'fermer' : 'détail' }}</button></td>
          </tr>
          @if (ouvert() === v.id) {
            <tr class="detail-ligne"><td colspan="6">
              @if (v.description) { <p class="petit pre">{{ v.description }}</p> }
              @if (v.statut === 'REJETE' && v.motif) { <div class="message erreur">Rejeté : {{ v.motif }}</div> }
              @if (v.soumisLe) { <div class="petit discret">Soumis par {{ v.soumisPar }} le {{ v.soumisLe | date:'d MMM y HH:mm' }}</div> }
              @if (v.valideLe) { <div class="petit discret">{{ v.statut === 'VALIDE' ? 'Validé' : 'Décidé' }} par {{ v.validePar }} le {{ v.valideLe | date:'d MMM y HH:mm' }}</div> }
              <h4 style="margin-top:10px">Preuves @if (v.preuveRequise) { <small class="discret">(obligatoire pour soumettre)</small> }</h4>
              <seap-pieces [pieces]="v.pieces" objetType="LIVRABLE" [objetId]="v.id" [modifiable]="v.modifiable && (v.peutSoumettre || l.peutDefinir)"
                           categorieFixe="LIVRABLE" (change)="charger()" />
              <div class="actions" style="margin-top:10px">
                @if (v.peutSoumettre) { <button class="btn petit" (click)="soumettre(v)">Soumettre pour validation</button> }
                @if (v.peutDecider) {
                  <button class="btn petit" (click)="decider(v, 'VALIDE')">Valider</button>
                  <input style="max-width:320px" placeholder="Motif (obligatoire pour rejeter)" [(ngModel)]="motif">
                  <button class="btn secondaire petit" [disabled]="!motif.trim()" (click)="decider(v, 'REJETE')">Rejeter</button>
                }
                @if (l.peutDefinir && v.modifiable) {
                  <button class="btn lien petit" (click)="editer(v)">Modifier</button>
                  @if (v.statut === 'PREVU' && !v.pieces.length) { <button class="btn lien petit" (click)="supprimer(v)">Supprimer</button> }
                }
              </div>
              @if (v.validations.length) { <seap-validations-histo [validations]="v.validations" /> }
            </td></tr>
          }
        }
        @if (!l.livrables.length) { <tr><td colspan="6" class="discret">Aucun livrable défini pour cet élément.</td></tr> }
      </tbody>
    </table>

    @if (l.peutDefinir) {
      @if (e(); as e) {
        <div class="carte surface" style="margin-top:12px">
          <h4>{{ e.id ? 'Modifier le livrable' : 'Nouveau livrable' }}</h4>
          <div class="grille-form">
            <div class="champ"><label>Code</label><input [(ngModel)]="e.code"></div>
            <div class="champ" style="grid-column:span 2"><label>Libellé</label><input [(ngModel)]="e.libelle"></div>
            <div class="champ"><label>Type</label><select [(ngModel)]="e.typeLivrable">@for (t of types; track t) { <option [value]="t">{{ t | libelle }}</option> }</select></div>
            <div class="champ"><label>Poids (%)</label><input type="number" min="0" max="100" step="0.5" [(ngModel)]="e.poids"></div>
            <div class="champ"><label>Échéance</label><input type="date" [(ngModel)]="e.echeance"></div>
            <div class="champ" style="grid-column:1/-1"><label>Description et critères d'acceptation</label><textarea rows="2" [(ngModel)]="e.description"></textarea></div>
          </div>
          <div class="actions">
            <label style="font-weight:400"><input type="checkbox" [(ngModel)]="e.conditionnePaiement"> conditionne les paiements</label>
            <label style="font-weight:400"><input type="checkbox" [(ngModel)]="e.preuveRequise"> preuve obligatoire</label>
            <button class="btn petit" [disabled]="!e.libelle.trim() || e.poids == null" (click)="enregistrer()">Enregistrer</button>
            <button class="btn lien petit" (click)="e_.set(null)">Annuler</button>
          </div>
          <p class="aide">Poids disponible : {{ 100 - l.sommePoids + (e.id ? (poidsInitial ?? 0) : 0) | pct:1 }}.</p>
        </div>
      } @else {
        <div class="actions" style="margin-top:12px"><button class="btn secondaire petit" (click)="nouveau()">Ajouter un livrable</button></div>
      }
    }
  } @else { <p class="discret">Chargement…</p> }`,
  styles: [`
    .detail-ligne > td { background: var(--surface); padding: 14px; }
    .pre { white-space: pre-line; } .alerte { color: var(--critique); }
  `]
})
export class LivrablesNoeudComponent implements OnChanges {
  private api = inject(ApiService);
  @Input({ required: true }) noeudId!: string;
  l = signal<LivrablesNoeud | null>(null);
  erreur = signal<string | null>(null);
  info = signal<string | null>(null);
  ouvert = signal<string | null>(null);
  e_ = signal<LivrableEdit | null>(null);
  e = this.e_.asReadonly();
  poidsInitial: number | null = null;
  motif = '';
  types = ['RAPPORT', 'ETUDE', 'OUVRAGE', 'LOGICIEL', 'FORMATION', 'AUTRE'];

  ngOnChanges() { this.e_.set(null); this.charger(); }

  charger() {
    this.api.livrables(this.noeudId).subscribe({ next: l => this.l.set(l), error: e => this.erreur.set(messageErreur(e)) });
  }
  private ok(m: string) { this.info.set(m); this.erreur.set(null); setTimeout(() => this.info.set(null), 4000); this.charger(); }
  private ko = (e: unknown) => { this.erreur.set(messageErreur(e)); this.info.set(null); };

  basculer(v: LivrableVue) { this.motif = ''; this.ouvert.set(this.ouvert() === v.id ? null : v.id); }
  nouveau() {
    this.poidsInitial = null;
    this.e_.set({ id: null, code: '', libelle: '', description: '', typeLivrable: 'RAPPORT', poids: null, echeance: null, conditionnePaiement: true, preuveRequise: true });
  }
  editer(v: LivrableVue) {
    this.poidsInitial = Number(v.poids);
    this.e_.set({ id: v.id, code: v.code ?? '', libelle: v.libelle, description: v.description ?? '', typeLivrable: v.typeLivrable ?? 'AUTRE',
      poids: Number(v.poids), echeance: v.echeance, conditionnePaiement: v.conditionnePaiement, preuveRequise: v.preuveRequise });
  }
  enregistrer() {
    const e = this.e(); if (!e) return;
    const f = { code: e.code || null, libelle: e.libelle, description: e.description || null, typeLivrable: e.typeLivrable, poids: Number(e.poids),
      echeance: e.echeance || null, conditionnePaiement: e.conditionnePaiement, preuveRequise: e.preuveRequise };
    const obs: Observable<unknown> = e.id ? this.api.modifierLivrable(e.id, f) : this.api.creerLivrable(this.noeudId, f);
    obs.subscribe({ next: () => { this.e_.set(null); this.ok('Livrable enregistré.'); }, error: this.ko });
  }
  supprimer(v: LivrableVue) { this.api.supprimerLivrable(v.id).subscribe({ next: () => { this.ouvert.set(null); this.ok('Livrable supprimé.'); }, error: this.ko }); }
  soumettre(v: LivrableVue) { this.api.soumettreLivrable(v.id).subscribe({ next: () => this.ok('Livrable soumis pour validation.'), error: this.ko }); }
  decider(v: LivrableVue, d: string) {
    this.api.deciderLivrable(v.id, d, d === 'REJETE' ? this.motif : undefined)
      .subscribe({ next: () => { this.motif = ''; this.ok(d === 'VALIDE' ? 'Livrable validé : le plafond de paiement est recalculé.' : 'Livrable rejeté.'); }, error: this.ko });
  }
}
