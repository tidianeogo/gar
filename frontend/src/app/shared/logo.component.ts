import { Component, Input } from '@angular/core';

/**
 * Marque GAR, dans la famille visuelle du SIGIF : trois arcs entrelacés (orange, vert, jaune) pour les trois axes
 * de l'appréciation (efficacité, efficience, cohérence) et mot-symbole gris.
 */
@Component({
  selector: 'gar-logo',
  standalone: true,
  template: `
  <span class="logo" [class.clair]="clair">
    <svg viewBox="0 0 32 32" aria-hidden="true"><g fill="none" stroke-width="3.2" stroke-linecap="round"><ellipse cx="16" cy="10.5" rx="4.6" ry="8" stroke="#FF6011" pathLength="100" stroke-dasharray="68 32" stroke-dashoffset="-40"/><ellipse cx="16" cy="10.5" rx="4.6" ry="8" stroke="#5DE30F" pathLength="100" stroke-dasharray="68 32" stroke-dashoffset="-40" transform="rotate(120 16 17)"/><ellipse cx="16" cy="10.5" rx="4.6" ry="8" stroke="#F1CF11" pathLength="100" stroke-dasharray="68 32" stroke-dashoffset="-40" transform="rotate(240 16 17)"/></g></svg>
    <span class="mot">GAR</span>
  </span>`,
  styles: [`
    .logo { display: inline-flex; align-items: center; gap: 10px; color: var(--gris-marque); }
    .logo.clair { color: #fff; }
    svg { width: 32px; height: 32px; }
    .mot { font-family: var(--titre); font-size: 26px; font-weight: 600; letter-spacing: -0.01em; line-height: 1; }
  `]
})
export class LogoComponent { @Input() clair = false; }
