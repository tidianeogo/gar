import { Component, Input, computed, signal } from '@angular/core';
import { PointHistorique } from '../core/modeles';
import { PctPipe } from './format.pipes';

/** Courbe en S : avancement prévu et réalisé, et consommation budgétaire, par période. */
@Component({
  selector: 'seap-courbe-s',
  standalone: true,
  imports: [PctPipe],
  template: `
  @if (points().length === 0) {
    <div class="vide">Pas encore d'historique pour cette période.</div>
  } @else {
  <svg [attr.viewBox]="'0 0 ' + L + ' ' + H" class="courbe" role="img" aria-label="Courbe d'avancement prévu et réalisé">
    @for (g of [0, 25, 50, 75, 100]; track g) {
      <line [attr.x1]="m" [attr.x2]="L - 10" [attr.y1]="y(g)" [attr.y2]="y(g)" class="grille" />
      <text [attr.x]="m - 8" [attr.y]="y(g) + 4" class="axe" text-anchor="end">{{ g }} %</text>
    }
    @for (p of points(); track p.periodeId; let i = $index) {
      <text [attr.x]="x(i)" [attr.y]="H - 8" class="axe" text-anchor="middle">{{ p.periode }}</text>
    }
    <polyline [attr.points]="trace('appPrevu')" class="prevu" />
    <polyline [attr.points]="trace('tcb')" class="tcb" />
    <polyline [attr.points]="trace('app')" class="realise" />
    @for (p of points(); track p.periodeId; let i = $index) {
      @if (p.app != null) { <circle [attr.cx]="x(i)" [attr.cy]="y(p.app)" r="4" class="pt-realise"><title>{{ p.periode }} : réalisé {{ p.app | pct }}</title></circle> }
      @if (p.tcb != null) { <circle [attr.cx]="x(i)" [attr.cy]="y(p.tcb)" r="3" class="pt-tcb"><title>{{ p.periode }} : TCB {{ p.tcb | pct }}</title></circle> }
    }
  </svg>
  <div class="legende">
    <span><i class="l-realise"></i>Avancement réalisé (APP)</span>
    <span><i class="l-prevu"></i>Avancement prévu</span>
    <span><i class="l-tcb"></i>Consommation budgétaire (TCB)</span>
  </div>
  }`,
  styles: [`
    .courbe { width: 100%; height: auto; display: block; }
    .grille { stroke: var(--filet); stroke-width: 1; }
    .axe { font-size: 11px; fill: var(--encre-3); font-family: var(--texte); }
    polyline { fill: none; stroke-width: 2.5; stroke-linejoin: round; }
    .realise { stroke: var(--encre); }
    .prevu { stroke: var(--cyan); stroke-dasharray: 6 5; }
    .tcb { stroke: var(--violet); stroke-width: 2; }
    .pt-realise { fill: var(--encre); }
    .pt-tcb { fill: var(--violet); }
    .legende { display: flex; gap: 18px; flex-wrap: wrap; font-size: 13px; color: var(--encre-2); margin-top: 8px; }
    .legende i { display: inline-block; width: 18px; height: 3px; margin-right: 6px; vertical-align: middle; }
    .l-realise { background: var(--encre); } .l-prevu { background: var(--cyan); } .l-tcb { background: var(--violet); }
  `]
})
export class CourbeSComponent {
  readonly L = 640; readonly H = 260; readonly m = 48;
  private donnees = signal<PointHistorique[]>([]);
  @Input() set historique(v: PointHistorique[] | null | undefined) { this.donnees.set(v ?? []); }
  points = computed(() => this.donnees());

  x(i: number) { const n = Math.max(1, this.points().length - 1); return this.m + 10 + (i * (this.L - this.m - 40)) / n; }
  y(v: number) { return 20 + (1 - Math.min(110, Math.max(0, v)) / 100) * (this.H - 60); }
  trace(cle: 'app' | 'appPrevu' | 'tcb') {
    return this.points().map((p, i) => p[cle] == null ? null : `${this.x(i)},${this.y(Number(p[cle]))}`).filter(Boolean).join(' ');
  }
}
