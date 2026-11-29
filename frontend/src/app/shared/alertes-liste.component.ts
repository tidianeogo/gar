import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AlerteVue } from '../core/modeles';
import { LibellePipe } from './format.pipes';

@Component({
  selector: 'seap-alertes-liste',
  standalone: true,
  imports: [RouterLink, LibellePipe],
  template: `
  @if (!alertes.length) { <div class="vide">Aucune alerte ouverte.</div> }
  @for (a of alertes.slice(0, max); track a.id) {
    <div class="alerte" [class]="a.gravite">
      <div class="tete"><span class="pastille" [class]="a.gravite">{{ a.gravite | libelle }}</span> <small class="discret">{{ a.code | libelle }}</small></div>
      <a [routerLink]="['/noeud', a.noeudId]"><strong>{{ a.noeud }}</strong></a>
      <div class="petit">{{ a.message }}</div>
    </div>
  }
  @if (alertes.length > max) { <a routerLink="/alertes" class="petit fleche">Voir les {{ alertes.length }} alertes </a> }`,
  styles: [`
    .alerte { padding: 12px 0 12px 14px; border-left: 3px solid var(--encre-4); border-bottom: 1px solid var(--filet); }
    .alerte.CRITIQUE { border-left-color: var(--critique); } .alerte.VIGILANCE { border-left-color: var(--vigilance); } .alerte.A_VERIFIER { border-left-color: var(--verifier); }
    .tete { margin-bottom: 4px; }
  `]
})
export class AlertesListeComponent {
  @Input() alertes: AlerteVue[] = [];
  @Input() max = 6;
}
