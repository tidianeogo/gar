import { Component, Input } from '@angular/core';

/** Marque SEAP : trois barres ascendantes (avancement) et mot-symbole. */
@Component({
  selector: 'seap-logo',
  standalone: true,
  template: `
  <span class="logo" [class.clair]="clair">
    <svg viewBox="0 0 32 32" aria-hidden="true"><defs><linearGradient id="seapg" x1="0" y1="1" x2="1" y2="0"><stop offset="0" stop-color="#00D7FC"/><stop offset="1" stop-color="#9175FD"/></linearGradient></defs>
      <rect x="3" y="17" width="7" height="12" fill="url(#seapg)"/><rect x="12.5" y="10" width="7" height="19" fill="url(#seapg)"/><rect x="22" y="3" width="7" height="26" fill="url(#seapg)"/></svg>
    <span class="mot">seap</span>
  </span>`,
  styles: [`
    .logo { display: inline-flex; align-items: center; gap: 10px; color: var(--encre); }
    .logo.clair { color: #fff; }
    svg { width: 28px; height: 28px; }
    .mot { font-family: var(--titre); font-size: 26px; font-weight: 500; letter-spacing: -0.02em; line-height: 1; }
  `]
})
export class LogoComponent { @Input() clair = false; }
