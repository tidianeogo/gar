import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { NoeudVue } from '../core/modeles';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from './format.pipes';

/** Liste de nœuds avec leurs indicateurs consolidés et un lien de descente. */
@Component({
  selector: 'seap-table-noeuds',
  standalone: true,
  imports: [RouterLink, PctPipe, IebPipe, MontantPipe, LibellePipe],
  template: `
  @if (!noeuds.length) { <div class="vide">{{ vide }}</div> }
  @else {
  <div class="defilement">
  <table class="tableau">
    <thead><tr>
      <th>{{ titre }}</th><th class="num">Poids</th><th style="min-width:170px">APP / prévu</th><th class="num">TCB</th>
      <th class="num">Budget</th><th class="num">IEB</th><th></th>
      <th class="num" title="Régularité des comités (nœud et descendants)">Comités</th><th class="num" title="Livrables validés, pondérés">Livrables</th>
    </tr></thead>
    <tbody>
      @for (n of noeuds; track n.id) {
        <tr class="cliquable" [routerLink]="['/noeud', n.id]">
          <td class="col-nom"><span class="code">{{ n.code }}</span> {{ n.libelle }}<br><small class="discret">{{ n.niveau }}@if (!n.porteSaisie) { · {{ n.nbEnfants }} sous-élément(s) }</small></td>
          <td class="num">{{ n.poidsStrategique }}</td>
          <td>
            <div class="ligne-app"><span class="mono">{{ n.conso?.appStrategique | pct }}</span>
              <div class="jauge"><span [style.width.%]="n.conso?.appStrategique ?? 0"></span>@if (n.conso?.appPrevu != null) { <i [style.left.%]="n.conso?.appPrevu"></i> }</div>
            </div>
          </td>
          <td class="num">{{ n.conso?.tcb | pct }}</td>
          <td class="num">{{ n.conso?.budgetReference | montant }}</td>
          <td class="num">{{ n.conso?.ieb | ieb }}</td>
          <td><span class="pastille" [class]="n.conso?.bandeIeb">{{ n.conso?.bandeIeb | libelle }}</span></td>
          <td class="num" [title]="(n.conso?.reunionsConformes ?? 0) + ' / ' + (n.conso?.reunionsAttendues ?? 0) + ' réunion(s)'">{{ n.conso?.tauxRegularite | pct:0 }}</td>
          <td class="num">{{ n.conso?.tauxLivrables | pct:0 }}@if (n.conso?.nbLivrablesRetard) { <small class="neg" title="livrable(s) en retard">⚑{{ n.conso?.nbLivrablesRetard }}</small> }</td>
        </tr>
      }
    </tbody>
  </table>
  </div>}`,
  styles: [`
    .col-nom { min-width: 240px; }
    .code { font-family: var(--titre); font-weight: 500; margin-right: 6px; }
    .neg { color: var(--critique); margin-left: 4px; }
    .ligne-app { display: grid; grid-template-columns: 58px 1fr; align-items: center; gap: 8px; }
  `]
})
export class TableNoeudsComponent {
  @Input() noeuds: NoeudVue[] = [];
  @Input() titre = 'Élément';
  @Input() vide = 'Aucun élément.';
}
