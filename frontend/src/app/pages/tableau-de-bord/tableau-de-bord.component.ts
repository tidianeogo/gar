import { Component, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { Synthese } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { AlertesListeComponent } from '../../shared/alertes-liste.component';
import { CourbeSComponent } from '../../shared/courbe-s.component';
import { KpisComponent } from '../../shared/kpis.component';
import { TableNoeudsComponent } from '../../shared/table-noeuds.component';
import { DatePipe } from '@angular/common';

@Component({
  selector: 'seap-tableau-de-bord',
  standalone: true,
  imports: [RouterLink, KpisComponent, CourbeSComponent, TableNoeudsComponent, AlertesListeComponent, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">01</span>Tableau de bord · {{ s()?.periode }}</div>
        <h1>{{ s()?.titre ?? 'Chargement…' }}</h1>
        <div class="barre-degrade"></div>
        @if (s()?.conso?.calculeLe) { <div class="sous-titre petit">Consolidé le {{ s()?.conso?.calculeLe | date:'d MMMM y à HH:mm' }}</div> }
      </div>
      @if (s()?.noeudId) { <a class="btn secondaire fleche" [routerLink]="['/noeud', s()?.noeudId]">Détail </a> }
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (s(); as d) {
      <seap-kpis [c]="d.conso" />
      <div class="grille-2">
        <div>
          <div class="section">
            <h3>Courbe en S</h3>
            <seap-courbe-s [historique]="d.historique" />
          </div>
          <div class="section">
            <h3>{{ d.titre === 'Portefeuille' ? 'Éléments de votre périmètre' : 'Décomposition' }}</h3>
            <seap-table-noeuds [noeuds]="d.elements" vide="Aucun élément sous ce nœud pour l'instant." />
          </div>
        </div>
        <div class="section">
          <h3>Alertes ouvertes <small class="discret">({{ d.alertes.length }})</small></h3>
          <seap-alertes-liste [alertes]="d.alertes" />
        </div>
      </div>
    }
  </div>`
})
export class TableauDeBordComponent {
  private api = inject(ApiService);
  private session = inject(SessionService);
  s = signal<Synthese | null>(null);
  erreur = signal<string | null>(null);

  constructor() {
    effect(() => {
      const p = this.session.periodeId();
      this.api.tableauDeBord(null, p).subscribe({ next: d => this.s.set(d), error: e => this.erreur.set(messageErreur(e)) });
    });
  }
}
