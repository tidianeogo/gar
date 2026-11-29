import { DatePipe } from '@angular/common';
import { Component, EventEmitter, Input, Output, inject, signal } from '@angular/core';
import { ApiService, messageErreur } from '../core/api.service';
import { PieceVue } from '../core/modeles';
import { LibellePipe } from './format.pipes';

/** Pièces justificatives d'une déclaration : liste, téléchargement, dépôt (avec position GPS si disponible). */
@Component({
  selector: 'seap-pieces',
  standalone: true,
  imports: [DatePipe, LibellePipe],
  template: `
  <div class="pieces">
    @for (p of pieces; track p.id) {
      <div class="piece">
        @if (p.categorie) { <span class="cat">{{ p.categorie | libelle }}</span> }
        <button class="btn lien" (click)="ouvrir(p)">{{ p.nomFichier }}</button>
        <small class="discret">{{ taille(p.taille) }} · {{ p.deposeLe | date:'d MMM y HH:mm' }}@if (p.latitude != null) { · GPS {{ p.latitude.toFixed(4) }}, {{ p.longitude?.toFixed(4) }} }</small>
        <small class="tres-discret" title="Empreinte SHA-256">#{{ p.empreinteSha256.slice(0, 10) }}</small>
        @if (modifiable) { <button class="btn lien petit" (click)="supprimer(p)">Retirer</button> }
      </div>
    }
    @if (!pieces.length) { <div class="petit discret">Aucune pièce jointe.</div> }
    @if (modifiable && objetId) {
      @if (categories.length) {
        <select class="choix-cat" [value]="categorie()" (change)="categorie.set($any($event.target).value)">
          <option value="">Nature du document…</option>
          @for (c of categories; track c) { <option [value]="c">{{ c | libelle }}</option> }
        </select>
      }
      <label class="btn secondaire petit depot" [class.inactif]="categories.length && !categorie()">{{ envoi() ? 'Envoi…' : 'Joindre une pièce' }}
        <input type="file" hidden (change)="deposer($event)" [disabled]="envoi() || (categories.length > 0 && !categorie())">
      </label>
    }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
  </div>`,
  styles: [`.piece { display: flex; gap: 10px; align-items: baseline; flex-wrap: wrap; padding: 4px 0; } .depot { margin-top: 8px; font-weight: 700; color: var(--encre); }
    .cat { font-size: 11px; font-weight: 700; letter-spacing: .05em; text-transform: uppercase; color: var(--encre-3); }
    .choix-cat { max-width: 240px; margin: 8px 8px 0 0; } .inactif { opacity: .45; pointer-events: none; }`]
})
export class PiecesComponent {
  private api = inject(ApiService);
  @Input() pieces: PieceVue[] = [];
  @Input() objetType = 'AVANCEMENT';
  @Input() objetId: string | null = null;
  @Input() modifiable = false;
  /** Natures de document proposées au dépôt (documents de réunion) ; vide = pas de choix. */
  @Input() categories: string[] = [];
  /** Nature imposée sans choix (ex. LIVRABLE). */
  @Input() categorieFixe: string | null = null;
  categorie = signal('');
  @Output() change = new EventEmitter<void>();
  envoi = signal(false);
  erreur = signal<string | null>(null);

  taille(o: number) { return o > 1e6 ? (o / 1e6).toFixed(1) + ' Mo' : Math.ceil(o / 1e3) + ' ko'; }

  ouvrir(p: PieceVue) {
    this.api.lienPiece(p.id).subscribe({ next: r => window.open(r.url, '_blank'), error: e => this.erreur.set(messageErreur(e)) });
  }

  supprimer(p: PieceVue) {
    this.api.supprimerPiece(p.id).subscribe({ next: () => this.change.emit(), error: e => this.erreur.set(messageErreur(e)) });
  }

  deposer(ev: Event) {
    const f = (ev.target as HTMLInputElement).files?.[0];
    if (!f || !this.objetId) return;
    this.envoi.set(true); this.erreur.set(null);
    const cat = this.categorieFixe ?? (this.categorie() || undefined);
    const envoyer = (lat?: number, lon?: number) => this.api.deposerPiece(this.objetType, this.objetId!, f, lat, lon, cat).subscribe({
      next: () => { this.envoi.set(false); this.categorie.set(''); (ev.target as HTMLInputElement).value = ''; this.change.emit(); },
      error: e => { this.envoi.set(false); this.erreur.set(messageErreur(e)); }
    });
    if (navigator.geolocation) {
      navigator.geolocation.getCurrentPosition(p => envoyer(p.coords.latitude, p.coords.longitude), () => envoyer(), { timeout: 4000 });
    } else envoyer();
  }
}
