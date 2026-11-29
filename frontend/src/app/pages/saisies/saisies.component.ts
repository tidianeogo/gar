import { DatePipe, LowerCasePipe } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { Tache } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe } from '../../shared/format.pipes';

/** Liste des saisies attendues de l'agent connecté pour la période. */
@Component({
  selector: 'seap-saisies',
  standalone: true,
  imports: [RouterLink, LibellePipe, DatePipe, LowerCasePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">06</span>Saisies · {{ session.periode()?.libelle }}</div>
        <h1>Mes saisies</h1>
        <div class="barre-degrade"></div>
        @if (session.periode(); as p) { <div class="sous-titre">Date limite de saisie : <strong>{{ p.limiteSaisie | date:'d MMMM y' }}</strong> · période {{ p.statut | libelle | lowercase }}</div> }
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    <div class="message">L'avancement physique et le décaissement sont saisis par deux agents distincts. Vous ne voyez que les saisies de votre rôle ; la corrélation est faite à la validation.</div>
    @if (!taches().length) { <div class="vide">Aucune saisie attendue de vous pour cette période.</div> }
    @else {
      <div class="defilement">
      <table class="tableau">
        <thead><tr><th>Élément</th><th>Saisie</th><th>Statut</th><th>Dernière modification</th><th></th></tr></thead>
        <tbody>
        @for (t of taches(); track t.noeudId + t.type) {
          <tr>
            <td><strong>{{ t.code }}</strong> {{ t.libelle }}<br><small class="discret">{{ t.chemin }}</small></td>
            <td>{{ t.type | libelle }}</td>
            <td><span class="pastille" [class]="t.statut">{{ t.statut | libelle }}</span></td>
            <td class="petit">{{ t.modifieLe ? (t.modifieLe | date:'d MMM y HH:mm') : '–' }}</td>
            <td class="droite"><a class="btn petit fleche" [class.secondaire]="!aFaire(t)"
                [routerLink]="['/saisies', t.type === 'AVANCEMENT' ? 'avancement' : 'decaissement', t.noeudId]">{{ aFaire(t) ? 'Saisir' : 'Ouvrir' }} </a></td>
          </tr>
        }
        </tbody>
      </table>
      </div>
    }
  </div>`
})
export class SaisiesComponent {
  private api = inject(ApiService);
  session = inject(SessionService);
  taches = signal<Tache[]>([]);
  erreur = signal<string | null>(null);

  constructor() {
    effect(() => {
      const p = this.session.periodeId();
      this.api.taches(p).subscribe({ next: d => this.taches.set(d), error: e => this.erreur.set(messageErreur(e)) });
    });
  }
  aFaire(t: Tache) { return ['A_SAISIR', 'BROUILLON', 'A_COMPLETER', 'REJETEE', 'CONTESTEE'].includes(t.statut); }
}
