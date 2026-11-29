import { Component, EventEmitter, Input, Output } from '@angular/core';
import { PointCorrelation, SeuilsIeb } from '../core/modeles';
import { IebPipe, PctPipe } from './format.pipes';

/** Nuage de corrélation APP (vertical) / TCB (horizontal) avec la bande d'alignement de l'IEB. */
@Component({
  selector: 'seap-nuage',
  standalone: true,
  imports: [PctPipe, IebPipe],
  template: `
  <svg [attr.viewBox]="'0 0 ' + T + ' ' + T" class="nuage" role="img" aria-label="Nuage APP / TCB">
    <polygon [attr.points]="bande()" class="bande" />
    <line [attr.x1]="x(0)" [attr.y1]="y(0)" [attr.x2]="x(100)" [attr.y2]="y(100)" class="diag" />
    @for (g of [0, 25, 50, 75, 100]; track g) {
      <line [attr.x1]="x(0)" [attr.x2]="x(100)" [attr.y1]="y(g)" [attr.y2]="y(g)" class="grille" />
      <line [attr.y1]="y(0)" [attr.y2]="y(100)" [attr.x1]="x(g)" [attr.x2]="x(g)" class="grille" />
      <text [attr.x]="x(0) - 6" [attr.y]="y(g) + 4" text-anchor="end" class="axe">{{ g }}</text>
      <text [attr.x]="x(g)" [attr.y]="y(0) + 16" text-anchor="middle" class="axe">{{ g }}</text>
    }
    <text [attr.x]="x(50)" [attr.y]="T - 4" text-anchor="middle" class="titre-axe">TCB (%)</text>
    <text [attr.x]="12" [attr.y]="y(50)" text-anchor="middle" class="titre-axe" [attr.transform]="'rotate(-90 12 ' + y(50) + ')'">APP (%)</text>
    @for (p of points; track p.noeudId) {
      @if (p.app != null && p.tcb != null) {
        <circle [attr.cx]="x(p.tcb)" [attr.cy]="y(p.app)" [attr.r]="rayon(p.budget)" [class]="'pt ' + p.bande" (click)="choisi.emit(p)">
          <title>{{ p.code }} {{ p.libelle }} · APP {{ p.app | pct }} · TCB {{ p.tcb | pct }} · IEB {{ p.ieb | ieb }}</title>
        </circle>
        <text [attr.x]="x(p.tcb) + rayon(p.budget) + 3" [attr.y]="y(p.app) + 4" class="etiquette">{{ p.code }}</text>
      }
    }
  </svg>
  <div class="legende petit discret">Bande verte : IEB entre {{ seuils?.aligne | ieb }} et {{ seuils?.haut | ieb }}. Sous la diagonale : surconsommation. Taille des points : budget.</div>`,
  styles: [`
    .nuage { width: 100%; max-width: 560px; display: block; }
    .grille { stroke: var(--filet); }
    .diag { stroke: var(--encre-4); stroke-dasharray: 4 4; }
    .bande { fill: rgba(19, 134, 90, .10); }
    .axe { font-size: 10px; fill: var(--encre-3); }
    .titre-axe { font-size: 11px; fill: var(--encre-2); font-weight: 700; }
    .pt { cursor: pointer; fill-opacity: .85; stroke: #fff; stroke-width: 1.5; }
    .pt.ALIGNE { fill: var(--ok); } .pt.VIGILANCE { fill: var(--vigilance); } .pt.CRITIQUE { fill: var(--critique); }
    .pt.A_VERIFIER { fill: var(--verifier); } .pt.NON_APPLICABLE { fill: var(--encre-4); }
    .etiquette { font-size: 10px; fill: var(--encre-2); }
    .legende { margin-top: 6px; }
  `]
})
export class NuageComponent {
  readonly T = 420; private readonly m = 40;
  @Input() points: PointCorrelation[] = [];
  @Input() seuils: SeuilsIeb | null | undefined;
  @Output() choisi = new EventEmitter<PointCorrelation>();

  x(v: number) { return this.m + (Math.min(100, Math.max(0, v)) / 100) * (this.T - this.m - 16); }
  y(v: number) { return this.T - this.m + 8 - (Math.min(100, Math.max(0, v)) / 100) * (this.T - this.m - 16); }
  rayon(b: number) { const max = Math.max(...this.points.map(p => Number(p.budget) || 1), 1); return 5 + 9 * Math.sqrt((Number(b) || 0) / max); }
  bande() {
    const a = this.seuils?.aligne ?? 0.95, h = this.seuils?.haut ?? 1.05;
    // zone entre les droites APP = h × TCB (haut) et APP = a × TCB (aligné)
    return [[0, 0], [100 / h, 100], [100, 100], [100, 100 * a]].map(([t, p]) => `${this.x(t)},${this.y(p)}`).join(' ');
  }
}
