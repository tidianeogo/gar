import { Component, Input } from '@angular/core';
import { Deblocage } from '../core/modeles';
import { MontantPipe, PctPipe } from './format.pipes';

/** Encadré « Déblocage des paiements » : plafond conditionné par les livrables, payé, disponible, motifs de suspension. */
@Component({
  selector: 'seap-deblocage',
  standalone: true,
  imports: [MontantPipe, PctPipe],
  template: `
  @if (d && d.mode !== 'DESACTIVE') {
    <div class="deblocage" [class.suspendu]="d.suspendu || (d.disponible !== null && d.disponible <= 0)">
      <div class="titre">Déblocage des paiements par les livrables
        <span class="petit discret">· règle {{ d.mode === 'PRORATA' ? 'au prorata des livrables validés' : 'par échéance des livrables' }}</span></div>
      @if (d.mode === 'PRORATA') {
        <div class="chiffres">
          <div><div class="v">{{ d.partDebloquee | pct:0 }}</div><div class="l">du budget débloqué@if (d.avanceDemarrage) { (dont avance {{ d.avanceDemarrage | pct:0 }}) }</div></div>
          <div><div class="v">{{ d.plafond | montant }}</div><div class="l">plafond payable sur {{ d.budgetReference | montant }}</div></div>
          <div><div class="v">{{ d.payeCumul | montant }}</div><div class="l">déjà payé ou en cours</div></div>
          <div><div class="v" [class.neg]="(d.disponible ?? 0) <= 0">{{ d.disponible | montant }}</div><div class="l">encore payable</div></div>
        </div>
        @if (d.mode === 'PRORATA') { <div class="barre"><span [style.width.%]="d.partDebloquee ?? 0"></span></div> }
      }
      @if (d.suspendu) { <div class="alerte">Paiements suspendus :</div> }
      @for (b of d.blocages; track b) { <div class="petit motif">• {{ b }}</div> }
      @if (d.livrablesAValider.length) {
        <div class="petit" style="margin-top:6px">Livrables dont la validation débloquera la suite : {{ d.livrablesAValider.join(' · ') }}</div>
      }
    </div>
  }`,
  styles: [`
    .deblocage { border: 1px solid var(--filet-fort); border-left: 4px solid var(--succes, #2e7d32); padding: 12px 16px; margin: 12px 0; background: var(--surface); }
    .deblocage.suspendu { border-left-color: var(--critique); }
    .titre { font-weight: 600; margin-bottom: 8px; }
    .chiffres { display: flex; gap: 28px; flex-wrap: wrap; }
    .v { font-family: var(--titre); font-size: 24px; font-weight: 300; line-height: 1.1; } .v.neg { color: var(--critique); }
    .l { font-size: 12px; color: var(--encre-3); }
    .barre { height: 6px; background: var(--filet); margin: 10px 0 4px; } .barre span { display: block; height: 100%; background: var(--encre-2, #444); }
    .alerte { color: var(--critique); font-weight: 600; margin-top: 8px; } .motif { color: var(--critique); }
  `]
})
export class DeblocageComponent { @Input() d: Deblocage | null = null; }
