import { NgTemplateOutlet } from '@angular/common';
import {
  AfterViewInit, Component, ElementRef, HostListener, TemplateRef, ViewChildren, QueryList, computed, contentChild, effect, inject, input, output, signal, untracked
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { Observable, map } from 'rxjs';

/** Un élément d'une table des matières ou d'un arbre, tel que l'explorateur l'affiche. */
export interface NoeudExplo {
  id: string;
  titre: string;
  code?: string | null;
  /** Ligne courte sous le titre (niveau, rédacteur…). */
  sousTitre?: string | null;
  /** Texte d'introduction affiché quand on se place sur ce nœud. */
  description?: string | null;
  pastille?: { classe: string; libelle: string } | null;
  /** Nombre de sous-éléments, même s'ils ne sont pas encore chargés (badge). */
  nbEnfants: number;
  /** Sous-éléments connus ; `undefined` : chargés à la demande par `chargerEnfants`. */
  enfants?: NoeudExplo[];
  /** Élément grisé (obsolète, hors périmètre…). */
  attenue?: boolean;
  /** Objet métier d'origine, pour les gabarits de la page. */
  donnee?: unknown;
}

/**
 * Explorateur descendant : on descend d'un niveau à la fois, on remonte par le bouton « Remonter », le fil d'Ariane ou le clavier
 * (Entrée ou → pour descendre, Échap ou ← pour remonter, ↑ ↓ pour passer d'un sous-élément à l'autre).
 *
 * Avec `cleUrl`, le chemin est porté par l'adresse (`?cle=id1~id2`) : le bouton Précédent du navigateur remonte aussi,
 * et un lien ou un rechargement rouvre le même niveau.
 *
 * La page fournit des gabarits facultatifs :
 *  - `#detail` (contexte : le nœud courant) : contenu propre au niveau courant (indicateurs, actions…) ;
 *  - `#carte` (contexte : un sous-élément) : informations complémentaires dans la carte d'un sous-élément ;
 *  - `#feuille` (contexte : le nœud courant) : contenu d'un élément sans sous-élément, à la place du message par défaut.
 */
@Component({
  selector: 'gar-explorateur',
  standalone: true,
  imports: [NgTemplateOutlet],
  template: `
  <section class="explorateur" [class.compact]="compact()" aria-label="Explorateur">
    <div class="barre-nav">
      <button type="button" class="btn remonter" [class.petit]="compact()" [disabled]="pile().length <= 1" (click)="remonter()"
              title="Remonter d'un niveau (Échap ou ←)">← Remonter</button>
      <nav class="fil" aria-label="Fil d'Ariane">
        @for (n of pile(); track n.id; let i = $index; let dernier = $last) {
          @if (!dernier) {
            <button type="button" class="miette" [title]="n.titre" (click)="allerA(i)">{{ i === 0 ? racine().titre : (n.code || n.titre) }}</button>
            <span class="sep" aria-hidden="true">/</span>
          } @else { <span class="courant" aria-current="page">{{ i === 0 ? racine().titre : (n.code ? n.code + ' · ' : '') + n.titre }}</span> }
        }
      </nav>
    </div>

    @if (courant(); as c) {
      <div class="zone" [attr.data-niveau]="pile().length">
        @if (!compact()) {
          <div class="tete-noeud">
            <h2>@if (c.code && pile().length > 1) { <span class="code">{{ c.code }}</span> }{{ c.titre }}</h2>
            @if (c.pastille) { <span class="pastille" [class]="c.pastille.classe">{{ c.pastille.libelle }}</span> }
          </div>
          @if (c.description) { <p class="intro">{{ c.description }}</p> }
        }
        @if (tplDetail(); as t) { <ng-container *ngTemplateOutlet="t; context: { $implicit: c }" /> }

        @if (enfants(c); as liste) {
          @if (liste.length) {
            <ul class="enfants" role="list">
              @for (e of liste; track e.id; let i = $index) {
                <li #carte class="carte" tabindex="0" role="button" [attr.data-id]="e.id" [class.attenue]="e.attenue" [class.choisie]="e.id === selection()"
                    [attr.aria-label]="(e.code ? e.code + ' ' : '') + e.titre + (e.nbEnfants ? ', ' + e.nbEnfants + ' sous-éléments' : '')"
                    (click)="ouvrir(e)" (keydown)="touche($event, e, i)">
                  <div class="infos">
                    <strong>@if (e.code) { <span class="code">{{ e.code }}</span> }{{ e.titre }}</strong>
                    @if (e.sousTitre) { <small>{{ e.sousTitre }}</small> }
                    @if (tplCarte(); as t) { <ng-container *ngTemplateOutlet="t; context: { $implicit: e }" /> }
                  </div>
                  <div class="droite">
                    @if (e.pastille) { <span class="pastille" [class]="e.pastille.classe">{{ e.pastille.libelle }}</span> }
                    @if (badge(e); as b) { <span class="badge" [class.feuille]="!e.nbEnfants">{{ b }}</span> }
                  </div>
                </li>
              }
            </ul>
          } @else if (pile().length > 1) {
            @if (tplFeuille(); as t) { <ng-container *ngTemplateOutlet="t; context: { $implicit: c }" /> }
            @else { <div class="fin-branche">Fin de cette branche. <strong>← Remonter</strong> ou <strong>Échap</strong> pour revenir au niveau précédent.</div> }
          } @else { <div class="vide">{{ vide() }}</div> }
        } @else { <div class="chargement">Chargement…</div> }
      </div>
    }
    @if (!compact()) {
      <div class="astuce"><strong>Entrée</strong> ou <strong>→</strong> pour descendre · <strong>Échap</strong> ou <strong>←</strong> pour remonter · <strong>↑ ↓</strong> pour parcourir</div>
    }
  </section>`,
  styles: [`
    :host { display: block; }
    .explorateur { border: 1px solid var(--filet-fort); background: var(--fond); }
    .barre-nav { display: flex; align-items: center; gap: 14px; padding: 12px 16px; background: var(--surface); border-bottom: 1px solid var(--filet); flex-wrap: wrap; }
    .remonter:disabled { background: var(--surface-2); border-color: var(--surface-2); color: var(--encre-4); opacity: 1; }
    .fil { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; font-size: 13px; color: var(--encre-3); min-width: 0; }
    .miette { background: none; border: none; padding: 0; font: inherit; color: var(--bleu); font-weight: 700; cursor: pointer; max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .miette:hover, .miette:focus-visible { text-decoration: underline; }
    .courant { color: var(--encre); font-weight: 700; }
    .zone { padding: 22px 22px 18px; animation: entree .18s ease-out; }
    @keyframes entree { from { opacity: 0; transform: translateX(8px); } to { opacity: 1; transform: none; } }
    @media (prefers-reduced-motion: reduce) { .zone { animation: none; } .carte { transition: none; } }
    .tete-noeud { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 6px; }
    .tete-noeud h2 { font-size: 22px; }
    .code { font-family: var(--titre); font-weight: 500; margin-right: 8px; }
    .intro { color: var(--encre-3); margin: 0 0 16px; line-height: 1.5; }
    .enfants { list-style: none; margin: 16px 0 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
    .carte { display: flex; justify-content: space-between; align-items: center; gap: 16px; padding: 13px 16px; border: 1px solid var(--filet);
      border-left: 3px solid transparent; cursor: pointer; transition: transform .15s ease, border-color .15s ease, background .15s ease; }
    .carte:hover, .carte:focus { outline: none; border-color: var(--filet-fort); border-left-color: var(--orange-marque); background: var(--surface); transform: translateX(4px); }
    .carte:focus-visible { box-shadow: 0 0 0 2px var(--bleu-vif); }
    .carte.choisie { border-left-color: var(--orange-marque); background: var(--surface); }
    .carte.attenue { opacity: .55; }
    .infos { min-width: 0; }
    .infos strong { display: block; font-size: 15px; margin-bottom: 2px; }
    .infos small { color: var(--encre-3); }
    .droite { display: flex; align-items: center; gap: 10px; flex-shrink: 0; }
    .badge { font-size: 12px; font-weight: 700; padding: 3px 10px; background: var(--encre); color: #fff; white-space: nowrap; }
    .badge.feuille { background: var(--surface-2); color: var(--encre-2); }
    .fin-branche { margin-top: 14px; padding: 14px 16px; border: 1px dashed var(--filet-fort); background: var(--surface); color: var(--encre-3); font-size: 14px; }
    .chargement { color: var(--encre-3); padding: 12px 0; }
    .astuce { padding: 8px 16px; border-top: 1px solid var(--filet); background: var(--surface); font-size: 12px; color: var(--encre-3); text-align: right; }
    /* Variante compacte (colonne latérale) */
    .compact .barre-nav { padding: 8px 10px; gap: 8px; }
    .compact .zone { padding: 8px; }
    .compact .enfants { margin-top: 0; gap: 4px; }
    .compact .carte { padding: 8px 10px; gap: 6px; font-size: 13px; flex-direction: column; align-items: stretch; }
    .compact .carte:hover, .compact .carte:focus { transform: none; }
    .compact .infos strong { font-size: 13px; font-weight: 400; }
    .compact .carte.choisie .infos strong { font-weight: 700; }
    .compact .droite { justify-content: space-between; gap: 6px; }
    .compact .badge { font-size: 11px; padding: 1px 7px; }
    .compact .fil { font-size: 12px; }
    @media (max-width: 700px) { .carte { flex-direction: column; align-items: flex-start; } .droite { align-self: flex-end; } }
  `]
})
export class ExplorateurComponent implements AfterViewInit {
  /** Nœud racine : ses enfants forment le premier niveau. */
  racine = input.required<NoeudExplo>();
  /** Chargement à la demande des enfants d'un nœud dont `enfants` n'est pas fourni. */
  chargerEnfants = input<((n: NoeudExplo) => Observable<NoeudExplo[]>) | null>(null);
  /** Nom du paramètre d'adresse qui porte le chemin ; sans lui, le chemin reste en mémoire. */
  cleUrl = input<string | null>(null);
  /** `descendre` : un sous-élément sans enfant s'ouvre comme un niveau ; `selectionner` : il est seulement choisi (événement `choisi`). */
  modeFeuille = input<'descendre' | 'selectionner'>('descendre');
  compact = input(false);
  vide = input('Aucun élément.');
  /** Identifiant de l'élément choisi (mode `selectionner`), mis en évidence. */
  selection = input<string | null>(null);

  choisi = output<NoeudExplo>();
  /** Nœud courant après chaque déplacement. */
  deplace = output<NoeudExplo>();

  tplDetail = contentChild<TemplateRef<unknown>>('detail');
  tplCarte = contentChild<TemplateRef<unknown>>('carte');
  tplFeuille = contentChild<TemplateRef<unknown>>('feuille');
  @ViewChildren('carte') private cartes!: QueryList<ElementRef<HTMLElement>>;

  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private hote: ElementRef<HTMLElement> = inject(ElementRef);
  private parametres = toSignal(this.route.queryParamMap.pipe(map(m => m)));
  /** Chemin en mémoire (sans `cleUrl`). */
  private cheminLocal = signal<string[]>([]);
  /** Enfants chargés à la demande, par identifiant de nœud. */
  private cache = signal<Map<string, NoeudExplo[]>>(new Map());
  private enCours = new Set<string>();
  private dernierCourant: string | null = null;
  private focusRetour: string | null = null;
  private focusEnAttente = false;

  /** Identifiants du chemin demandé (sans la racine). */
  private chemin = computed(() => {
    const cle = this.cleUrl();
    if (!cle) return this.cheminLocal();
    const v = this.parametres()?.get(cle);
    return v ? v.split('~').filter(Boolean) : [];
  });

  /** Chemin résolu dans l'arbre, racine comprise ; il s'arrête au premier identifiant introuvable ou pas encore chargé. */
  pile = computed<NoeudExplo[]>(() => {
    const p: NoeudExplo[] = [this.racine()];
    for (const id of this.chemin()) {
      const liste = this.enfants(p[p.length - 1]);
      const n = liste?.find(x => x.id === id);
      if (!n) break;
      p.push(n);
    }
    return p;
  });
  courant = computed(() => this.pile()[this.pile().length - 1]);

  constructor() {
    // Nouvelle racine (rechargement des données) : on vide le cache des enfants chargés à la demande.
    effect(() => { this.racine(); untracked(() => { this.cache.set(new Map()); this.enCours.clear(); }); }, { allowSignalWrites: true });
    // Charge les enfants manquants le long du chemin demandé, puis ceux du nœud courant.
    effect(() => {
      const pile = this.pile();
      const dernier = pile[pile.length - 1];
      if (this.enfants(dernier) === undefined) untracked(() => this.charger(dernier));
    }, { allowSignalWrites: true });
    // Un chemin demandé plus long que le chemin résolu, alors que tout est chargé : identifiant disparu, on corrige l'adresse.
    effect(() => {
      const pile = this.pile(), chemin = this.chemin();
      const dernier = pile[pile.length - 1];
      if (chemin.length > pile.length - 1 && this.enfants(dernier) !== undefined)
        untracked(() => this.aller(pile.slice(1).map(n => n.id), true));
    }, { allowSignalWrites: true });
    // Après chaque déplacement : focus sur le premier sous-élément, pour enchaîner au clavier.
    effect(() => {
      const c = this.courant();
      if (c.id === this.dernierCourant) return;
      const premier = this.dernierCourant !== null;
      this.dernierCourant = c.id;
      untracked(() => this.deplace.emit(c));
      if (premier) { this.focusEnAttente = true; setTimeout(() => this.poserFocus()); }
    });
  }

  /** Les sous-éléments peuvent arriver après le déplacement (chargement à la demande) : le focus attend qu'ils soient affichés. */
  ngAfterViewInit() { this.cartes.changes.subscribe(() => this.poserFocus()); }

  private poserFocus() {
    if (!this.focusEnAttente || !this.cartes?.length) return;
    const retour = this.focusRetour ? this.hote.nativeElement.querySelector<HTMLElement>(`.carte[data-id="${CSS.escape(this.focusRetour)}"]`) : null;
    (retour ?? this.cartes.first.nativeElement).focus({ preventScroll: true });
    this.focusEnAttente = false;
    this.focusRetour = null;
  }

  enfants(n: NoeudExplo): NoeudExplo[] | undefined {
    if (n.enfants) return n.enfants;
    if (!n.nbEnfants) return [];
    return this.cache().get(n.id);
  }

  private charger(n: NoeudExplo) {
    const f = this.chargerEnfants();
    if (!f || this.enCours.has(n.id)) return;
    this.enCours.add(n.id);
    f(n).subscribe({
      next: l => this.cache.update(m => new Map(m).set(n.id, l)),
      error: () => this.cache.update(m => new Map(m).set(n.id, [])),
    });
  }

  badge(e: NoeudExplo) {
    if (this.compact()) return e.nbEnfants > 0 ? `${e.nbEnfants} →` : '';
    if (e.nbEnfants > 0) return `${e.nbEnfants} sous-élément${e.nbEnfants > 1 ? 's' : ''} →`;
    return this.modeFeuille() === 'selectionner' ? 'Ouvrir' : 'Détails →';
  }

  ouvrir(e: NoeudExplo) {
    if (!e.nbEnfants && this.modeFeuille() === 'selectionner') { this.choisi.emit(e); return; }
    this.aller([...this.pile().slice(1).map(n => n.id), e.id]);
  }

  remonter() {
    if (this.pile().length > 1) {
      // Le focus revient sur la carte d'où l'on venait.
      this.focusRetour = this.courant().id;
      this.aller(this.pile().slice(1, -1).map(n => n.id));
    }
  }

  allerA(i: number) { this.aller(this.pile().slice(1, i + 1).map(n => n.id)); }

  /** Va directement à un chemin d'identifiants (utilisé par la page pour ouvrir un élément précis). */
  aller(ids: string[], remplacer = false) {
    const cle = this.cleUrl();
    if (!cle) { this.cheminLocal.set(ids); return; }
    this.router.navigate([], { relativeTo: this.route, queryParams: { [cle]: ids.length ? ids.join('~') : null }, queryParamsHandling: 'merge', replaceUrl: remplacer });
  }

  touche(ev: KeyboardEvent, e: NoeudExplo, i: number) {
    if (ev.key === 'Enter' || ev.key === ' ' || (ev.key === 'ArrowRight' && e.nbEnfants > 0)) { ev.preventDefault(); ev.stopPropagation(); this.ouvrir(e); }
    else if (ev.key === 'ArrowDown' || ev.key === 'ArrowUp') {
      ev.preventDefault();
      const l = this.cartes.toArray();
      l[Math.max(0, Math.min(l.length - 1, i + (ev.key === 'ArrowDown' ? 1 : -1)))]?.nativeElement.focus();
    }
  }

  /** Échap ou ← remontent, sauf pendant une saisie, dans une fenêtre modale ou si un autre élément a déjà traité la touche. */
  @HostListener('document:keydown', ['$event'])
  clavier(ev: KeyboardEvent) {
    if (ev.defaultPrevented || ev.altKey || ev.ctrlKey || ev.metaKey || (ev.key !== 'Escape' && ev.key !== 'ArrowLeft')) return;
    const cible = ev.target as HTMLElement | null;
    if (cible && (cible.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(cible.tagName))) return;
    if (document.querySelector('.voile')) return;
    // Plusieurs explorateurs sur la page : seul celui qui a le focus (ou le premier) réagit.
    const tous = Array.from(document.querySelectorAll('gar-explorateur'));
    const actif = tous.find(x => x.contains(document.activeElement)) ?? tous[0];
    if (actif !== this.hote.nativeElement) return;
    if (this.pile().length > 1) { ev.preventDefault(); this.remonter(); }
  }
}
