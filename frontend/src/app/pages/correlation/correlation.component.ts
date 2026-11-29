import { Component, effect, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { PointCorrelation } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from '../../shared/format.pipes';
import { NuageComponent } from '../../shared/nuage.component';

/** Corrélation entre avancement physique (agent physique) et décaissement (agent financier). */
@Component({
  selector: 'seap-correlation',
  standalone: true,
  imports: [RouterLink, NuageComponent, PctPipe, IebPipe, MontantPipe, LibellePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">05</span>Corrélation physique / financier</div>
        <h1>Avancement et décaissement</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Deux saisies indépendantes, rapprochées ici : chaque point est un élément de saisie, placé selon son APP validé et son TCB validé.</div>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    <div class="grille-2">
      <div class="section"><seap-nuage [points]="points()" [seuils]="session.moi()?.seuilsIeb" (choisi)="aller($event)" /></div>
      <div class="section">
        <h3>Éléments à examiner</h3>
        <table class="tableau">
          <thead><tr><th>Élément</th><th class="num">APP</th><th class="num">TCB</th><th class="num">IEB</th></tr></thead>
          <tbody>
          @for (p of tries(); track p.noeudId) {
            <tr class="cliquable" [routerLink]="['/noeud', p.noeudId]">
              <td><strong>{{ p.code }}</strong> {{ p.libelle }}<br><small class="discret">budget {{ p.budget | montant }}</small></td>
              <td class="num">{{ p.app | pct }}</td><td class="num">{{ p.tcb | pct }}</td>
              <td class="num"><span class="pastille" [class]="p.bande">{{ p.ieb | ieb }}</span></td>
            </tr>
          }
          </tbody>
        </table>
      </div>
    </div>
  </div>`
})
export class CorrelationComponent {
  private api = inject(ApiService);
  private router = inject(Router);
  session = inject(SessionService);
  points = signal<PointCorrelation[]>([]);
  erreur = signal<string | null>(null);
  private ordre: Record<string, number> = { CRITIQUE: 0, VIGILANCE: 1, A_VERIFIER: 2, ALIGNE: 3, NON_APPLICABLE: 4 };

  constructor() {
    effect(() => {
      const p = this.session.periodeId();
      this.api.correlation(p).subscribe({ next: d => this.points.set(d), error: e => this.erreur.set(messageErreur(e)) });
    });
  }
  tries() { return [...this.points()].sort((a, b) => (this.ordre[a.bande] ?? 9) - (this.ordre[b.bande] ?? 9)); }
  aller(p: PointCorrelation) { this.router.navigate(['/noeud', p.noeudId]); }
}
