import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { JournalAudit } from '../../core/modeles';

/** Journal d'audit chaîné (chaque entrée scelle la précédente) et contrôle d'intégrité. */
@Component({
  selector: 'seap-admin-audit',
  standalone: true,
  imports: [DatePipe, FormsModule],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">A3</span>Exploitation et audit</div>
        <h1>Journal d'audit</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Toutes les actions sensibles : saisies, décisions, affectations, paramétrage. Chaque entrée contient l'empreinte de la précédente, ce qui rend toute altération détectable.</div>
      </div>
      <div class="actions">
        <button class="btn secondaire" (click)="verifier()">Vérifier l'intégrité</button>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (integrite(); as i) {
      @if (i.integre) { <div class="message succes">Chaîne intègre : aucune entrée n'a été modifiée ou supprimée.</div> }
      @else { <div class="message erreur">Chaîne rompue à partir de l'entrée n° {{ i.premiereEntreeAlteree }}.</div> }
    }
    <div class="actions" style="margin-bottom:12px"><input placeholder="Filtrer (acteur, action, détail)…" [(ngModel)]="filtre" style="max-width:360px"></div>
    <div class="defilement"><table class="tableau petit">
      <thead><tr><th>N°</th><th>Horodatage</th><th>Acteur</th><th>Action</th><th>Objet</th><th>Détail</th><th>Empreinte</th></tr></thead>
      <tbody>
      @for (j of filtrees(); track j.id) {
        <tr><td class="num">{{ j.id }}</td><td class="nowrap">{{ j.horodatage | date:'d MMM y HH:mm:ss' }}</td><td>{{ j.acteur }}</td>
          <td class="nowrap"><strong>{{ j.action }}</strong></td><td class="nowrap">{{ j.objetType }}</td><td>{{ j.details }}</td>
          <td class="tres-discret mono" [title]="j.hashChaine">{{ j.hashChaine.slice(0, 12) }}</td></tr>
      }
      </tbody>
    </table></div>
  </div>`
})
export class AdminAuditComponent {
  private api = inject(ApiService);
  journal = signal<JournalAudit[]>([]);
  erreur = signal<string | null>(null);
  integrite = signal<{ integre: boolean; premiereEntreeAlteree?: number } | null>(null);
  filtre = '';

  constructor() { this.api.journal(500).subscribe({ next: j => this.journal.set(j), error: e => this.erreur.set(messageErreur(e)) }); }
  filtrees() {
    const f = this.filtre.toLowerCase();
    return this.journal().filter(j => !f || `${j.acteur} ${j.action} ${j.details ?? ''} ${j.objetType ?? ''}`.toLowerCase().includes(f));
  }
  verifier() { this.api.verifierJournal().subscribe({ next: r => this.integrite.set(r), error: e => this.erreur.set(messageErreur(e)) }); }
}
