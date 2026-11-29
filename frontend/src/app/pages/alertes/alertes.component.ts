import { DatePipe } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { AlerteVue } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe } from '../../shared/format.pipes';

@Component({
  selector: 'seap-alertes',
  standalone: true,
  imports: [RouterLink, FormsModule, LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">04</span>Contrôles de cohérence</div>
        <h1>Alertes</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Générées automatiquement à chaque consolidation : IEB hors bande, décaissement sans progression, progression sans décaissement, écart au planning, saisie manquante.</div>
      </div>
      <div class="actions">
        <select [(ngModel)]="filtreGravite" style="width:auto">
          <option value="">Toutes gravités</option><option value="CRITIQUE">Critique</option><option value="VIGILANCE">Vigilance</option><option value="A_VERIFIER">À vérifier</option>
        </select>
        <select [(ngModel)]="filtreStatut" style="width:auto">
          <option value="">Tous statuts</option><option value="OUVERTE">Ouvertes</option><option value="PRISE_EN_CHARGE">Prises en charge</option><option value="CLOSE">Closes</option>
        </select>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (!filtrees().length) { <div class="vide">Aucune alerte pour ces critères.</div> }
    @else {
      <div class="defilement">
      <table class="tableau">
        <thead><tr><th>Gravité</th><th>Élément</th><th>Contrôle</th><th>Constat</th><th>Statut</th><th>Créée</th><th></th></tr></thead>
        <tbody>
        @for (a of filtrees(); track a.id) {
          <tr>
            <td><span class="pastille" [class]="a.gravite">{{ a.gravite | libelle }}</span></td>
            <td><a [routerLink]="['/noeud', a.noeudId]">{{ a.noeud }}</a></td>
            <td class="nowrap">{{ a.code | libelle }}</td>
            <td>{{ a.message }}@if (a.commentaire) { <br><small class="discret">« {{ a.commentaire }} »</small> }</td>
            <td><span class="pastille" [class]="a.statut">{{ a.statut | libelle }}</span></td>
            <td class="nowrap petit">{{ a.creeLe | date:'d MMM y' }}</td>
            <td class="nowrap"><button class="btn petit secondaire" (click)="ouvrir(a)">Traiter</button></td>
          </tr>
        }
        </tbody>
      </table>
      </div>
    }
  </div>
  @if (choisie(); as a) {
    <div class="voile" (click)="choisie.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <button class="fermer" (click)="choisie.set(null)">×</button>
        <h2>Traiter l'alerte</h2>
        <p><strong>{{ a.noeud }}</strong> · {{ a.code | libelle }}</p>
        <p class="discret">{{ a.message }}</p>
        <div class="champ"><label>Nouveau statut</label>
          <select [(ngModel)]="statut"><option value="OUVERTE">Ouverte</option><option value="PRISE_EN_CHARGE">Prise en charge</option><option value="CLOSE">Close</option></select>
        </div>
        <div class="champ"><label>Commentaire (tracé au journal d'audit)</label><textarea rows="3" [(ngModel)]="commentaire"></textarea></div>
        <div class="actions"><button class="btn" (click)="enregistrer(a)">Enregistrer</button><button class="btn secondaire" (click)="choisie.set(null)">Annuler</button></div>
      </div>
    </div>
  }`
})
export class AlertesComponent {
  private api = inject(ApiService);
  private session = inject(SessionService);
  alertes = signal<AlerteVue[]>([]);
  erreur = signal<string | null>(null);
  choisie = signal<AlerteVue | null>(null);
  filtreGravite = '';
  filtreStatut = '';
  statut = 'PRISE_EN_CHARGE';
  commentaire = '';
  private rafraichir = signal(0);

  constructor() {
    effect(() => {
      this.rafraichir();
      const p = this.session.periodeId();
      this.api.alertes(p).subscribe({ next: d => this.alertes.set(d), error: e => this.erreur.set(messageErreur(e)) });
    });
  }

  filtrees(): AlerteVue[] {
    return this.alertes().filter(a => (!this.filtreGravite || a.gravite === this.filtreGravite) && (!this.filtreStatut || a.statut === this.filtreStatut));
  }

  ouvrir(a: AlerteVue) { this.choisie.set(a); this.statut = a.statut === 'OUVERTE' ? 'PRISE_EN_CHARGE' : a.statut; this.commentaire = a.commentaire ?? ''; }

  enregistrer(a: AlerteVue) {
    this.api.traiterAlerte(a.id, this.statut, this.commentaire).subscribe({
      next: () => { this.choisie.set(null); this.rafraichir.update(x => x + 1); },
      error: e => this.erreur.set(messageErreur(e))
    });
  }
}
