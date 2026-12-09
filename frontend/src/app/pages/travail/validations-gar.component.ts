import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { ValidationAttente } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';

/** E-COM-02 · Mes validations : tout ce qui attend une action de l'utilisateur, cadre de performance et documents confondus. */
@Component({
  selector: 'gar-validations-gar',
  standalone: true,
  imports: [LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">E-COM-02</span>Travail</div>
        <h1>Mes validations</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Éléments soumis qui attendent votre décision, selon vos habilitations.</div>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (liste(); as l) {
      @for (g of groupes(); track g.module) {
        <div class="cadran section">
          <div class="tete"><strong>{{ g.module === 'DOCUMENTS' ? 'Documents du GAR' : 'Cadre de performance' }}</strong> <span class="petit discret">{{ g.items.length }} élément(s)</span></div>
          <div class="corps defilement">
            <table class="tableau">
              <thead><tr><th>Objet</th><th>Élément</th><th>Périmètre</th><th>État</th><th>Étape attendue</th><th>Depuis</th></tr></thead>
              <tbody>@for (v of g.items; track $index) {
                <tr class="cliquable" (click)="ouvrir(v)"><td>{{ v.objet | libelle }}</td><td><strong>{{ v.code }}</strong> {{ v.libelle }}</td><td>{{ v.perimetre ?? '—' }}</td>
                  <td><span class="pastille" [class]="v.etat ?? ''">{{ v.etat | libelle }}</span></td><td class="petit">{{ v.etape ?? '—' }}</td>
                  <td class="petit">{{ v.depuis ? (v.depuis | date:'d MMM y') : '—' }}</td></tr>
              }</tbody>
            </table>
          </div>
        </div>
      } @empty { <div class="vide">Rien n'attend votre validation.</div> }
    } @else if (!erreur()) { <div class="vide">Chargement…</div> }
  </div>`
})
export class ValidationsGarComponent {
  private api = inject(ApiService);
  private router = inject(Router);
  liste = signal<ValidationAttente[] | null>(null);
  erreur = signal<string | null>(null);
  groupes = computed(() => {
    const m = new Map<string, ValidationAttente[]>();
    for (const v of this.liste() ?? []) m.set(v.module, [...(m.get(v.module) ?? []), v]);
    return [...m.entries()].map(([module, items]) => ({ module, items }));
  });

  constructor() {
    this.api.validationsGar().subscribe({ next: l => this.liste.set(l), error: e => this.erreur.set(messageErreur(e)) });
  }

  ouvrir(v: ValidationAttente) { this.router.navigateByUrl(v.lien); }
}
