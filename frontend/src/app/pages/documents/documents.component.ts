import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { DocumentsCampagne } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';

/**
 * E-DOC-01 · Élaboration des PAP (et recueil) · E-DOC-04 · Élaboration du DPPD.
 * Les documents s'ouvrent au passage de la campagne en version initiale (R-DOC-009) ; la DPB peut aussi les ouvrir à la main.
 */
@Component({
  selector: 'gar-documents',
  standalone: true,
  imports: [FormsModule, RouterLink, LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">{{ type() === 'DPPD' ? 'E-DOC-04' : 'E-DOC-01' }}</span>Documents du GAR · campagne {{ campagne() }}</div>
        <h1>{{ type() === 'DPPD' ? 'Élaboration du DPPD' : 'Élaboration des PAP' }}</h1>
        <div class="barre-degrade"></div>
        @if (docs(); as d) {
          <div class="sous-titre">Phase de la campagne : <strong>{{ d.phase ? (d.phase | libelle) : 'aucune' }}</strong>
            · {{ type() === 'DPPD' ? 'programmation ' + (d.campagne + 1) + '–' + (d.campagne + 3) : 'PAP de l\\'exercice ' + (d.campagne + 1) }}</div>
        }
      </div>
      <div class="actions">
        <select [ngModel]="campagne()" (ngModelChange)="campagne.set($event); charger()" style="width:auto">
          @for (a of annees(); track a) { <option [ngValue]="a">Campagne {{ a }}</option> }
        </select>
        @if (docs()?.peutOuvrir) { <button class="btn" (click)="ouvrir()">Ouvrir les documents de la campagne</button> }
      </div>
    </div>
    @if (message()) { <div class="message succes">{{ message() }}</div> }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    @if (docs(); as d) {
      @if (!d.ouverts) {
        <div class="vide">Les documents de la campagne {{ d.campagne }} ne sont pas encore ouverts. Ils s'ouvrent automatiquement quand la campagne CMR passe en
          « Version initiale » (R-DOC-009){{ d.peutOuvrir ? ', ou dès maintenant avec le bouton ci-dessus' : '' }}.</div>
      } @else {
        <div class="cadran">
          <div class="corps defilement">
            <table class="tableau">
              <thead><tr><th>Document</th>@if (type() !== 'DPPD') { <th>Programme</th> }<th>Statut</th><th class="num">Sections rédigées</th>
                <th class="num">Contrôles bloquants</th><th>Source</th><th>Gabarit</th><th>Validé le</th></tr></thead>
              <tbody>
                @for (x of liste(); track x.id) {
                  <tr class="cliquable" [routerLink]="['/documents', x.id]">
                    <td><strong>{{ x.code }}</strong><br><small class="discret">{{ x.typeDocument | libelle }}</small></td>
                    @if (type() !== 'DPPD') { <td>{{ x.programme ?? '—' }}</td> }
                    <td><span class="pastille" [class]="x.statut">{{ x.statut | libelle }}</span></td>
                    <td class="num">{{ x.nbRedigees }}/{{ x.nbSections }}</td>
                    <td class="num">@if (x.nbBloquants) { <span class="pastille ROUGE">{{ x.nbBloquants }}</span> } @else { <span class="pastille VERT">0</span> }</td>
                    <td>@if (x.sourceModifiee) { <span class="pastille ORANGE">Source modifiée</span> } @else { <span class="discret">à jour</span> }</td>
                    <td class="petit">{{ x.gabarit }}</td>
                    <td class="petit">{{ x.valideLe ? (x.valideLe | date:'d MMM y') : '—' }}</td>
                  </tr>
                } @empty { <tr><td colspan="8" class="discret">Aucun document de ce type dans votre périmètre.</td></tr> }
              </tbody>
            </table>
          </div>
        </div>
        <p class="petit discret">Circuit {{ type() === 'DPPD' ? 'CIR-08 : sections rédigées par la CEP et les RPROG, intégrées par le CPROG, validées par le CPROG puis transmises à la DPB' :
          'CIR-06 / CIR-07 : sections d\\'action rédigées par les RACTION et intégrées par le RPROG ; PAP soumis par le RPROG et validé par le CPROG. Le recueil (CIR-09) se génère quand tous les PAP sont validés (R-DOC-008)' }}.
          Les tableaux sont lus à la source à chaque ouverture, puis figés à la validation (R-DOC-005).</p>
      }
    } @else if (!erreur()) { <div class="vide">Chargement…</div> }
  </div>`
})
export class DocumentsComponent {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  type = signal<'PAP' | 'DPPD'>('PAP');
  campagne = signal(new Date().getFullYear());
  docs = signal<DocumentsCampagne | null>(null);
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  annees = computed(() => {
    const an = new Date().getFullYear();
    return [...new Set([an + 1, an, an - 1, ...(this.docs()?.campagnes ?? [])])].sort((a, b) => b - a);
  });
  liste = computed(() => (this.docs()?.documents ?? []).filter(d => this.type() === 'DPPD' ? d.typeDocument === 'DPPD' : d.typeDocument !== 'DPPD'));

  constructor() {
    this.route.data.subscribe(d => { this.type.set(d['type'] ?? 'PAP'); this.charger(); });
  }

  charger() {
    this.erreur.set(null);
    this.api.documents(this.campagne()).subscribe({ next: d => this.docs.set(d), error: e => this.erreur.set(messageErreur(e)) });
  }

  ouvrir() {
    this.api.ouvrirDocuments(this.campagne()).subscribe({
      next: r => { this.message.set(r.crees.length ? `${r.crees.length} document(s) ouvert(s) : ${r.crees.join(', ')}` : 'Tous les documents étaient déjà ouverts'); this.charger(); },
      error: e => this.erreur.set(messageErreur(e))
    });
  }
}
