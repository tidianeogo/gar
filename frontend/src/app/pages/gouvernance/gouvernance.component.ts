import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { ComiteVue, SuiviLivrables } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe, PctPipe, frequence } from '../../shared/format.pipes';

/** Vue transversale : régularité des comités et livrables à valider ou en retard, sur le périmètre de l'utilisateur. */
@Component({
  selector: 'seap-gouvernance',
  standalone: true,
  imports: [RouterLink, DatePipe, PctPipe, LibellePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">05</span>Gouvernance et livrables · {{ session.periode()?.libelle }}</div>
        <h1>Gouvernance et livrables</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Régularité des comités (réunions tenues avec tous leurs documents dans les délais) et livrables qui conditionnent les paiements.</div>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    <div class="kpis-ligne">
      <div><div class="v" [class.faible]="(taux() ?? 100) < seuil()">{{ taux() | pct:0 }}</div><div class="l">régularité globale ({{ conformes() }} / {{ attendues() }} réunions conformes)</div></div>
      <div><div class="v">{{ comites().length }}</div><div class="l">comités suivis</div></div>
      <div><div class="v">{{ l()?.aValider?.length ?? 0 }}</div><div class="l">livrables à valider</div></div>
      <div><div class="v" [class.faible]="(l()?.enRetard?.length ?? 0) > 0">{{ l()?.enRetard?.length ?? 0 }}</div><div class="l">livrables en retard</div></div>
    </div>

    <div class="section">
      <h3>Comités</h3>
      @if (!comites().length) { <div class="vide">Aucun comité dans votre périmètre.</div> }
      @else {
        <div class="defilement"><table class="tableau">
          <thead><tr><th>Comité</th><th>Élément</th><th>Fréquence</th><th class="num">Conformes / attendues</th><th class="num">Régularité</th><th>Prochaine réunion</th></tr></thead>
          <tbody>
            @for (c of comites(); track c.id) {
              <tr>
                <td>{{ c.libelle }}<br><small class="discret">{{ c.typeLibelle }}</small></td>
                <td><a [routerLink]="['/noeud', c.noeudId]">{{ c.noeud }}</a></td>
                <td>{{ freq(c.frequenceMois) }}</td>
                <td class="num">{{ c.reunionsConformes }} / {{ c.reunionsAttendues }}</td>
                <td class="num"><strong [class.faible]="(c.tauxRegularite ?? 100) < seuil()">{{ c.tauxRegularite | pct:0 }}</strong></td>
                <td>{{ c.prochaineReunion ? (c.prochaineReunion | date:'d MMM y') : '–' }}</td>
              </tr>
            }
          </tbody>
        </table></div>
      }
    </div>

    @if (l(); as l) {
      <div class="section">
        <h3>Livrables à valider</h3>
        @if (!l.aValider.length) { <div class="vide">Aucun livrable soumis en attente de votre décision.</div> }
        @else {
          <table class="tableau"><thead><tr><th>Livrable</th><th>Élément</th><th class="num">Poids</th><th>Soumis</th><th>Paiement</th></tr></thead><tbody>
            @for (v of l.aValider; track v.id) {
              <tr><td>{{ v.libelle }}</td><td><a [routerLink]="['/noeud', v.noeudId]">{{ v.noeud }}</a></td><td class="num">{{ v.poids | pct:1 }}</td>
                <td>{{ v.soumisPar }}<br><small class="discret">{{ v.soumisLe | date:'d MMM y' }}</small></td><td class="petit">{{ v.conditionnePaiement ? 'Conditionne' : '–' }}</td></tr>
            }
          </tbody></table>
        }
      </div>
      <div class="section">
        <h3>Livrables en retard</h3>
        @if (!l.enRetard.length) { <div class="vide">Aucun livrable en retard.</div> }
        @else {
          <table class="tableau"><thead><tr><th>Livrable</th><th>Élément</th><th class="num">Poids</th><th>Échéance</th><th>Statut</th><th>Paiement</th></tr></thead><tbody>
            @for (v of l.enRetard; track v.id) {
              <tr><td>{{ v.libelle }}</td><td><a [routerLink]="['/noeud', v.noeudId]">{{ v.noeud }}</a></td><td class="num">{{ v.poids | pct:1 }}</td>
                <td>{{ v.echeance | date:'d MMM y' }}</td><td><span class="pastille" [class]="v.statut">{{ v.statut | libelle }}</span></td>
                <td class="petit">@if (v.conditionnePaiement) { <span class="critique">bloque les paiements</span> } @else { – }</td></tr>
            }
          </tbody></table>
        }
      </div>
    }
  </div>`,
  styles: [`
    .kpis-ligne { display: flex; gap: 36px; flex-wrap: wrap; margin: 8px 0 20px; }
    .v { font-family: var(--titre); font-size: 34px; font-weight: 300; line-height: 1.1; }
    .l { font-size: 12px; color: var(--encre-3); max-width: 220px; }
    .faible, .critique { color: var(--critique); }
  `]
})
export class GouvernanceComponent {
  private api = inject(ApiService);
  session = inject(SessionService);
  comites = signal<ComiteVue[]>([]);
  l = signal<SuiviLivrables | null>(null);
  erreur = signal<string | null>(null);
  freq = frequence;
  seuil = () => this.session.moi()?.seuilRegularite ?? 80;
  attendues = computed(() => this.comites().reduce((s, c) => s + c.reunionsAttendues, 0));
  conformes = computed(() => this.comites().reduce((s, c) => s + c.reunionsConformes, 0));
  // règle GAR : somme des numérateurs / somme des dénominateurs, jamais la moyenne des taux
  taux = computed(() => this.attendues() ? 100 * this.conformes() / this.attendues() : null);

  constructor() {
    effect(() => {
      const p = this.session.periodeId();
      this.api.suiviGouvernance(p).subscribe({ next: c => this.comites.set(c), error: e => this.erreur.set(messageErreur(e)) });
    });
    this.api.suiviLivrables().subscribe({ next: l => this.l.set(l), error: e => this.erreur.set(messageErreur(e)) });
  }
}
