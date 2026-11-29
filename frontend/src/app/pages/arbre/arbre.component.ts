import { Component, effect, inject, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { NoeudVue } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from '../../shared/format.pipes';
import { NouveauNoeudComponent } from '../noeud/nouveau-noeud.component';

/** Vue descendante (top-down) : l'arbre des résultats à partir des plus hauts nœuds du périmètre. */
@Component({
  selector: 'seap-arbre',
  standalone: true,
  imports: [RouterLink, NgTemplateOutlet, PctPipe, IebPipe, MontantPipe, LibellePipe, NouveauNoeudComponent],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">02</span>Vue descendante</div>
        <h1>Arbre des résultats</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Cibles, poids et budgets descendent ; saisies et consolidations remontent. Dépliez un élément pour voir sa décomposition.</div>
      </div>
      <div class="actions">
        <button class="btn secondaire" (click)="toutDeplier()">Tout déplier</button>
        @if (peutCreerRacine()) { <button class="btn" (click)="creation.set(true)">Nouveau {{ libelleRacine() }}</button> }
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    <div class="arbre">
      <div class="ligne entete">
        <div>Élément</div><div class="num">Poids</div><div>Avancement (APP)</div><div class="num">TCB</div><div class="num">Budget</div><div class="num">IEB</div><div></div>
      </div>
      @for (n of racines(); track n.id) { <ng-container *ngTemplateOutlet="ligne; context: { $implicit: n, prof: 0 }" /> }
      @if (!racines().length && !erreur()) { <div class="vide">Aucun élément dans votre périmètre.</div> }
    </div>
  </div>

  <ng-template #ligne let-n let-prof="prof">
    <div class="ligne" [class.feuille]="n.porteSaisie">
      <div class="lib" [style.padding-left.px]="prof * 22">
        @if (!n.porteSaisie && n.nbEnfants > 0) {
          <button class="plier" (click)="basculer(n)" [attr.aria-label]="ouverts().has(n.id) ? 'Replier' : 'Déplier'">{{ ouverts().has(n.id) ? '−' : '+' }}</button>
        } @else { <span class="plier vide-b"></span> }
        <a [routerLink]="['/noeud', n.id]"><span class="code">{{ n.code }}</span> {{ n.libelle }}</a>
        <small class="discret niv">{{ n.niveau }}</small>
      </div>
      <div class="num">{{ n.poidsStrategique }}</div>
      <div class="app"><span class="mono">{{ n.conso?.appStrategique | pct }}</span>
        <div class="jauge"><span [style.width.%]="n.conso?.appStrategique ?? 0"></span>@if (n.conso?.appPrevu != null) { <i [style.left.%]="n.conso?.appPrevu"></i> }</div></div>
      <div class="num">{{ n.conso?.tcb | pct }}</div>
      <div class="num">{{ n.conso?.budgetReference | montant }}</div>
      <div class="num">{{ n.conso?.ieb | ieb }}</div>
      <div><span class="pastille" [class]="n.conso?.bandeIeb">{{ n.conso?.bandeIeb | libelle }}</span></div>
    </div>
    @if (ouverts().has(n.id)) {
      @for (e of (enfants()[n.id] || []); track e.id) { <ng-container *ngTemplateOutlet="ligne; context: { $implicit: e, prof: prof + 1 }" /> }
    }
  </ng-template>

  @if (creation()) { <seap-nouveau-noeud [parent]="null" (ferme)="creation.set(false)" (cree)="recharger()" /> }`,
  styles: [`
    .arbre { border-top: 1px solid var(--filet-fort); }
    .ligne { display: grid; grid-template-columns: minmax(280px, 3fr) 60px minmax(160px, 1.4fr) 80px 100px 60px 120px; gap: 12px; align-items: center; padding: 9px 4px; border-bottom: 1px solid var(--filet); }
    .ligne.entete { font-size: 12px; letter-spacing: .08em; text-transform: uppercase; color: var(--encre-3); font-weight: 700; }
    .ligne:not(.entete):hover { background: var(--surface); }
    .num { text-align: right; font-variant-numeric: tabular-nums; }
    .lib { display: flex; align-items: center; gap: 8px; min-width: 0; }
    .lib a { color: var(--encre); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .code { font-family: var(--titre); font-weight: 500; margin-right: 4px; }
    .niv { white-space: nowrap; }
    .plier { width: 22px; height: 22px; flex: 0 0 22px; border: 1px solid var(--filet-fort); background: #fff; cursor: pointer; font-size: 15px; line-height: 1; color: var(--encre); }
    .vide-b { border-color: transparent; background: transparent; cursor: default; }
    .app { display: grid; grid-template-columns: 58px 1fr; gap: 8px; align-items: center; }
    .defile { overflow-x: auto; }
    @media (max-width: 1100px) { .ligne { grid-template-columns: minmax(220px, 2fr) 50px 140px 70px 0 60px 110px; } .ligne > :nth-child(5) { display: none; } }
  `]
})
export class ArbreComponent {
  private api = inject(ApiService);
  session = inject(SessionService);
  racines = signal<NoeudVue[]>([]);
  enfants = signal<Record<string, NoeudVue[]>>({});
  ouverts = signal<Set<string>>(new Set());
  erreur = signal<string | null>(null);
  creation = signal(false);

  constructor() {
    effect(() => { this.session.periodeId(); this.recharger(); }, { allowSignalWrites: true });
  }

  recharger() {
    const p = this.session.periodeId();
    this.api.racines(p).subscribe({
      next: r => {
        this.racines.set(r);
        this.enfants.set({});
        const ouverts = [...this.ouverts()];
        this.ouverts.set(new Set());
        (ouverts.length ? ouverts : r.map(x => x.id)).forEach(id => this.ouvrir(id));
      },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  private ouvrir(id: string) {
    this.api.enfants(id, this.session.periodeId()).subscribe({
      next: e => {
        this.enfants.update(m => ({ ...m, [id]: e }));
        this.ouverts.update(s => new Set(s).add(id));
      },
      error: () => { /* nœud hors périmètre détaillé : on ne déplie pas */ }
    });
  }

  basculer(n: NoeudVue) {
    if (this.ouverts().has(n.id)) this.ouverts.update(s => { const x = new Set(s); x.delete(n.id); return x; });
    else this.ouvrir(n.id);
  }

  toutDeplier() {
    const tous = Object.values(this.enfants()).flat().concat(this.racines()).filter(n => !n.porteSaisie);
    tous.forEach(n => { if (!this.ouverts().has(n.id)) this.ouvrir(n.id); });
  }

  peutCreerRacine() {
    return (this.session.moi()?.affectations ?? []).some(a => !a.noeudId && ['DECIDEUR', 'CHEF_PROGRAMME'].includes(a.role));
  }
  libelleRacine() { return (this.session.niveau(1)?.libelle ?? 'programme').toLowerCase(); }
}
