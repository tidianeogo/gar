import { Component, computed, effect, inject, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { NoeudVue } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from '../../shared/format.pipes';
import { NouveauNoeudComponent } from '../noeud/nouveau-noeud.component';
import { ExplorateurComponent, NoeudExplo } from '../../shared/explorateur.component';
import { map } from 'rxjs';

const LIBELLES_BANDE: Record<string, string> = { ALIGNE: 'Aligné', VIGILANCE: 'Vigilance', CRITIQUE: 'Critique', A_VERIFIER: 'À vérifier', NON_APPLICABLE: 'Non applicable' };

/** Vue descendante (top-down) : l'arbre des résultats à partir des plus hauts nœuds du périmètre. */
@Component({
  selector: 'gar-arbre',
  standalone: true,
  imports: [RouterLink, NgTemplateOutlet, PctPipe, IebPipe, MontantPipe, LibellePipe, NouveauNoeudComponent, ExplorateurComponent],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">02</span>Vue descendante</div>
        <h1>Arbre des résultats</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Cibles, poids et budgets descendent ; saisies et consolidations remontent. Descendez d'un niveau à la fois pour voir la décomposition d'un élément.</div>
      </div>
      <div class="actions">
        <div class="bascule-vue" role="group" aria-label="Présentation">
          <button type="button" class="btn petit" [class.secondaire]="vue() !== 'explorer'" (click)="vue.set('explorer')">Explorer</button>
          <button type="button" class="btn petit" [class.secondaire]="vue() !== 'tableau'" (click)="vue.set('tableau')">Vue d'ensemble</button>
        </div>
        @if (vue() === 'tableau') { <button class="btn secondaire" (click)="toutDeplier()">Tout déplier</button> }
        @if (peutCreerRacine()) { <button class="btn" (click)="creation.set(true)">Nouveau {{ libelleRacine() }}</button> }
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    @if (vue() === 'explorer') {
      <gar-explorateur [racine]="racine()" [chargerEnfants]="chargeur" cleUrl="n" vide="Aucun élément dans votre périmètre.">
        <ng-template #carte let-e>
          @if (vueNoeud(e); as n) {
            <div class="mesures">
              <span class="app"><span class="mono">APP {{ n.conso?.appStrategique | pct }}</span>
                <span class="jauge"><span [style.width.%]="n.conso?.appStrategique ?? 0"></span>@if (n.conso?.appPrevu != null) { <i [style.left.%]="n.conso?.appPrevu"></i> }</span></span>
              <span>TCB {{ n.conso?.tcb | pct }}</span><span>IEB {{ n.conso?.ieb | ieb }}</span><span>Budget {{ n.conso?.budgetReference | montant }}</span>
            </div>
          }
        </ng-template>
        <ng-template #detail let-e>
          @if (vueNoeud(e); as n) {
            <div class="kpis-niveau">
              <div><small>Poids</small><strong>{{ n.poidsStrategique }}</strong></div>
              <div><small>Avancement (APP)</small><strong>{{ n.conso?.appStrategique | pct }}</strong>
                <span class="jauge"><span [style.width.%]="n.conso?.appStrategique ?? 0"></span>@if (n.conso?.appPrevu != null) { <i [style.left.%]="n.conso?.appPrevu"></i> }</span></div>
              <div><small>TCB</small><strong>{{ n.conso?.tcb | pct }}</strong></div>
              <div><small>Budget</small><strong>{{ n.conso?.budgetReference | montant }}</strong></div>
              <div><small>IEB</small><strong>{{ n.conso?.ieb | ieb }}</strong></div>
            </div>
            <a class="btn petit secondaire fleche" [routerLink]="['/noeud', n.id]">Ouvrir la fiche {{ n.niveau.toLowerCase() }} </a>
          }
        </ng-template>
        <ng-template #feuille let-e>
          <div class="fin-niveau discret">@if (vueNoeud(e)?.porteSaisie) { Élément de saisie : l'avancement et les décaissements se déclarent sur sa fiche. } @else { Aucun sous-élément pour l'instant. }
            <strong>Échap</strong> pour remonter.</div>
        </ng-template>
      </gar-explorateur>
    } @else {
    <div class="arbre">
      <div class="ligne entete">
        <div>Élément</div><div class="num">Poids</div><div>Avancement (APP)</div><div class="num">TCB</div><div class="num">Budget</div><div class="num">IEB</div><div></div>
      </div>
      @for (n of racines(); track n.id) { <ng-container *ngTemplateOutlet="ligne; context: { $implicit: n, prof: 0 }" /> }
      @if (!racines().length && !erreur()) { <div class="vide">Aucun élément dans votre périmètre.</div> }
    </div>
    }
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

  @if (creation()) { <gar-nouveau-noeud [parent]="null" (ferme)="creation.set(false)" (cree)="recharger()" /> }`,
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
    .bascule-vue { display: inline-flex; } .bascule-vue .btn + .btn { margin-left: -1px; }
    .mesures { display: flex; flex-wrap: wrap; gap: 6px 16px; margin-top: 6px; font-size: 12px; color: var(--encre-3); align-items: center; }
    .mesures .app { display: inline-flex; align-items: center; gap: 8px; }
    .mesures .jauge { width: 90px; display: inline-block; }
    .kpis-niveau .jauge { display: block; margin-top: 6px; }
    .kpis-niveau { display: grid; grid-template-columns: repeat(auto-fit, minmax(130px, 1fr)); gap: 12px; margin: 8px 0 14px; }
    .kpis-niveau > div { border-left: 3px solid var(--filet-fort); padding: 4px 10px; }
    .kpis-niveau small { display: block; color: var(--encre-3); font-size: 12px; }
    .kpis-niveau strong { font-size: 18px; font-family: var(--titre); font-weight: 500; }
    .fin-niveau { margin-top: 14px; padding: 14px 16px; border: 1px dashed var(--filet-fort); background: var(--surface); font-size: 14px; }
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
  vue = signal<'explorer' | 'tableau'>('explorer');

  /** Le portefeuille en table des matières : les nœuds racines du périmètre, puis leurs enfants chargés à la demande. */
  racine = computed<NoeudExplo>(() => {
    const r = this.racines();
    return { id: 'racine', titre: this.session.moi()?.organisation?.nom ?? 'Portefeuille',
      description: 'Choisissez un ' + this.libelleRacine() + ' puis descendez jusqu\'aux activités. Les cibles, poids et budgets descendent ; saisies et consolidations remontent.',
      nbEnfants: r.length, enfants: r.map(n => this.explo(n)) };
  });
  chargeur = (e: NoeudExplo) => this.api.enfants(e.id, this.session.periodeId()).pipe(map(l => l.map(n => this.explo(n))));

  private explo(n: NoeudVue): NoeudExplo {
    return { id: n.id, code: n.code, titre: n.libelle, sousTitre: n.niveau + ' · poids ' + n.poidsStrategique, nbEnfants: n.porteSaisie ? 0 : n.nbEnfants,
      pastille: n.conso?.bandeIeb ? { classe: n.conso.bandeIeb, libelle: LIBELLES_BANDE[n.conso.bandeIeb] ?? n.conso.bandeIeb } : null, donnee: n };
  }
  vueNoeud(e: NoeudExplo) { return e.donnee as NoeudVue | undefined; }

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
    return (this.session.moi()?.affectations ?? []).some(a => !a.noeudId && ['CPROG', 'RPROG'].includes(a.role));
  }
  libelleRacine() { return (this.session.niveau(1)?.libelle ?? 'programme').toLowerCase(); }
}
