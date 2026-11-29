import { Component, Input, inject } from '@angular/core';
import { SessionService } from '../core/session.service';
import { Conso } from '../core/modeles';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from './format.pipes';

/** Indicateurs d'un nœud : APP, TCB, IEB, complétude, régularité des comités, livrables validés. */
@Component({
  selector: 'seap-kpis',
  standalone: true,
  imports: [PctPipe, IebPipe, MontantPipe, LibellePipe],
  template: `
  <div class="grille-kpi">
    <div class="kpi accent">
      <div class="libelle">Avancement physique (APP)</div>
      <div class="valeur">{{ c?.appStrategique | pct }}</div>
      <div class="detail">
        @if (c?.appPrevu != null) { prévu {{ c?.appPrevu | pct }} · écart <strong [class.neg]="ecart() < 0">{{ ecart() > 0 ? '+' : '' }}{{ ecart() | pct }}</strong> }
        @else { aucun planning daté }
      </div>
      @if (c?.appBudgetaire != null && c?.appBudgetaire !== c?.appStrategique) { <div class="detail">pondéré budget : {{ c?.appBudgetaire | pct }}</div> }
    </div>
    <div class="kpi">
      <div class="libelle">Consommation budgétaire (TCB)</div>
      <div class="valeur">{{ c?.tcb | pct }}</div>
      <div class="detail">{{ c?.montantConsomme | montant }} sur {{ c?.budgetReference | montant:false:true }}</div>
      <div class="detail">engagé {{ c?.montantEngage | montant }}</div>
    </div>
    <div class="kpi">
      <div class="libelle">Efficience (IEB)</div>
      <div class="valeur">{{ c?.ieb | ieb }}</div>
      <div class="detail"><span class="pastille" [class]="c?.bandeIeb">{{ c?.bandeIeb | libelle }}</span></div>
    </div>
    <div class="kpi">
      <div class="libelle">Complétude des saisies</div>
      <div class="valeur">{{ c?.completudeSaisie | pct:0 }}</div>
      <div class="detail">{{ c?.nbSaisiesRecues ?? 0 }} reçue(s) sur {{ c?.nbSaisiesAttendues ?? 0 }}
        @if (c?.nbEnfantsEnAlerte) { · <strong class="neg">{{ c?.nbEnfantsEnAlerte }} élément(s) en alerte</strong> }</div>
    </div>
    <div class="kpi">
      <div class="libelle">Régularité des comités</div>
      <div class="valeur" [class]="classeRegularite()">{{ c?.tauxRegularite | pct:0 }}</div>
      <div class="detail">@if (c?.reunionsAttendues) { {{ c?.reunionsConformes }} réunion(s) conforme(s) sur {{ c?.reunionsAttendues }} attendue(s) depuis janvier } @else { aucun comité ou aucune réunion encore attendue }</div>
    </div>
    <div class="kpi">
      <div class="libelle">Livrables validés (pondéré)</div>
      <div class="valeur">{{ c?.tauxLivrables | pct:0 }}</div>
      <div class="detail">{{ c?.nbLivrablesValides ?? 0 }} validé(s) sur {{ c?.nbLivrables ?? 0 }}
        @if (c?.nbLivrablesRetard) { · <strong class="neg">{{ c?.nbLivrablesRetard }} en retard</strong> }</div>
    </div>
  </div>`,
  styles: [`.neg { color: var(--critique); } .valeur.faible { color: var(--critique); } .valeur.moyen { color: var(--vigilance); }`]
})
export class KpisComponent {
  @Input() c: Conso | null | undefined;
  private session = inject(SessionService);
  /** Couleur selon le seuil de régularité (80 % par défaut ; moitié du seuil = critique). */
  classeRegularite() {
    const t = this.c?.tauxRegularite; if (t == null) return '';
    const seuil = this.session.moi()?.seuilRegularite ?? 80;
    return t < seuil / 2 ? 'faible' : t < seuil ? 'moyen' : '';
  }
  ecart() { return (Number(this.c?.appStrategique ?? 0) - Number(this.c?.appPrevu ?? 0)); }
}
