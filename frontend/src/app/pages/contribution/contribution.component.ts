import { Component, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { Maillon } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { IebPipe, LibellePipe, PctPipe } from '../../shared/format.pipes';

/** Vue ascendante (bottom-up) : comment chaque élément confié contribue jusqu'à l'objectif stratégique. */
@Component({
  selector: 'seap-contribution',
  standalone: true,
  imports: [RouterLink, PctPipe, IebPipe, LibellePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">03</span>Vue ascendante</div>
        <h1>Ma contribution</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Pour chaque élément qui vous est confié, sa part dans le niveau supérieur et dans l'objectif de tête.</div>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (chaines() && !chaines()!.length) { <div class="vide">Aucun élément ne vous est affecté directement.</div> }
    @for (c of chaines(); track c[0].noeud.id) {
      <div class="chaine">
        @for (m of c; track m.noeud.id; let i = $index; let dernier = $last) {
          <a class="maillon" [class.tete]="i === 0" [routerLink]="['/noeud', m.noeud.id]">
            <div class="niv">{{ m.noeud.niveau }}</div>
            <div class="nom"><span class="code">{{ m.noeud.code }}</span> {{ m.noeud.libelle }}</div>
            <div class="chiffres">
              <span>APP <strong>{{ m.noeud.conso?.appStrategique | pct }}</strong></span>
              <span>IEB <span class="pastille" [class]="m.noeud.conso?.bandeIeb">{{ m.noeud.conso?.ieb | ieb }}</span></span>
            </div>
            @if (!dernier) { <div class="part petit">pèse <strong>{{ m.partDansParent | pct }}</strong> du niveau supérieur</div> }
            @else { <div class="part petit">objectif de tête</div> }
          </a>
          @if (!dernier) { <div class="lien">→</div> }
        }
        <div class="poids-racine petit">Poids dans l'objectif de tête : <strong>{{ c[0].partDansRacine | pct:2 }}</strong>
          · contribution actuelle ≈ <strong>{{ contribution(c) | pct:2 }}</strong> d'avancement de l'objectif</div>
      </div>
    }
  </div>`,
  styles: [`
    .chaine { display: flex; flex-wrap: wrap; align-items: stretch; gap: 0; margin-bottom: 28px; border-top: 1px solid var(--filet); padding-top: 16px; }
    .maillon { flex: 1 1 200px; max-width: 280px; border: 1px solid var(--filet); padding: 14px; color: var(--encre); background: #fff; }
    .maillon:hover { text-decoration: none; border-color: var(--bleu); }
    .maillon.tete { border-top: 3px solid; border-image: var(--degrade) 1; }
    .niv { font-size: 11px; letter-spacing: .12em; text-transform: uppercase; color: var(--encre-3); }
    .nom { font-family: var(--titre); font-size: 16px; margin: 4px 0 8px; }
    .code { color: var(--encre-3); font-family: var(--texte); font-size: 13px; }
    .chiffres { display: flex; gap: 14px; font-size: 13px; align-items: center; }
    .part { margin-top: 8px; color: var(--encre-3); }
    .lien { align-self: center; padding: 0 10px; color: var(--violet); font-size: 20px; }
    .poids-racine { flex-basis: 100%; margin-top: 10px; color: var(--encre-2); }
  `]
})
export class ContributionComponent {
  private api = inject(ApiService);
  private session = inject(SessionService);
  chaines = signal<Maillon[][] | null>(null);
  erreur = signal<string | null>(null);

  constructor() {
    effect(() => {
      const p = this.session.periodeId();
      this.api.contribution(p).subscribe({ next: d => this.chaines.set(d), error: e => this.erreur.set(messageErreur(e)) });
    });
  }

  /** Points d'avancement de la racine apportés par l'élément : part dans la racine × APP de l'élément. */
  contribution(c: Maillon[]): number | null {
    const app = c[0].noeud.conso?.appStrategique;
    return app == null ? null : (c[0].partDansRacine * app) / 100;
  }
}
