import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { EvenementGar } from '../../core/modeles';

const OBJETS = [
  { code: '', libelle: 'Tous les objets' },
  { code: 'OBJECTIF_PERF', libelle: 'Objectifs' }, { code: 'RESULTAT_ATTENDU', libelle: 'Résultats attendus' }, { code: 'INDICATEUR', libelle: 'Indicateurs' },
  { code: 'ACTION', libelle: 'CMR (cibles, compléments)' }, { code: 'CAMPAGNE_CMR', libelle: 'Campagnes' }, { code: 'VERSION_SUIVI', libelle: 'Versions de suivi' },
  { code: 'DOCUMENT', libelle: 'Documents' }, { code: 'SECTION_DOCUMENT', libelle: 'Sections' }, { code: 'GABARIT', libelle: 'Gabarits' },
];

/** E-COM-03 · Historique : journal des actions du GAR (qui, quoi, quand), filtrable par objet et par texte. */
@Component({
  selector: 'gar-historique',
  standalone: true,
  imports: [FormsModule, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">E-COM-03</span>Travail</div>
        <h1>Historique</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Créations, soumissions, validations, retours, changements de phase et corrections sous gel, tracés avec leur auteur.</div>
      </div>
      <div class="actions">
        <select [(ngModel)]="objet" (ngModelChange)="charger()" style="width:auto">@for (o of objets; track o.code) { <option [value]="o.code">{{ o.libelle }}</option> }</select>
        <input [(ngModel)]="q" (keyup.enter)="charger()" placeholder="Code, auteur, motif…" style="width:220px">
        <button class="btn secondaire" (click)="charger()">Filtrer</button>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    <div class="cadran"><div class="corps defilement">
      <table class="tableau">
        <thead><tr><th>Quand</th><th>Qui</th><th>Action</th><th>Objet</th><th>Détail</th></tr></thead>
        <tbody>@for (e of evenements(); track e.id) {
          <tr><td class="nowrap petit">{{ e.horodatage | date:'d MMM y, HH:mm' }}</td><td>{{ e.acteur }}</td><td><code>{{ e.action }}</code></td>
            <td class="petit">{{ e.objetType }}</td><td class="petit">{{ e.details }}</td></tr>
        } @empty { <tr><td colspan="5" class="discret">Aucun événement.</td></tr> }</tbody>
      </table>
    </div></div>
  </div>`
})
export class HistoriqueComponent {
  private api = inject(ApiService);
  objets = OBJETS;
  objet = '';
  q = '';
  evenements = signal<EvenementGar[]>([]);
  erreur = signal<string | null>(null);

  constructor() { this.charger(); }

  charger() {
    this.api.historiqueGar(this.objet || null, this.q.trim() || null).subscribe({ next: l => this.evenements.set(l), error: e => this.erreur.set(messageErreur(e)) });
  }
}
