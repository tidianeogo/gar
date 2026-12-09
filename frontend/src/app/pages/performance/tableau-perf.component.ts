import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { CompteEtats, TableauBordPerf } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';

const LIBELLES_REF: Record<string, string> = {
  objectifsGeneraux: 'Objectifs généraux', objectifsSpecifiques: 'Objectifs spécifiques',
  resultats: 'Résultats attendus', indicateurs: 'Indicateurs'
};

/** E-COM-01 · Tableau de bord de la performance : référentiels, élaboration du CMR et appréciation de la version de suivi de chaque programme. */
@Component({
  selector: 'gar-tableau-perf',
  standalone: true,
  imports: [RouterLink, LibellePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">E-COM-01</span>Cadre de performance</div>
        <h1>Tableau de bord de la performance</h1>
        <div class="barre-degrade"></div>
        @if (tb(); as t) {
          <div class="sous-titre">Campagne CMR {{ t.cmr.campagne.exercice }} · phase <strong>{{ t.cmr.campagne.phase | libelle }}</strong>
            · suivi {{ t.exercice }}</div>
        }
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    @if (tb(); as t) {
      <div class="message" [class.attention]="t.gel.gel !== 'LIBRE'"><strong>Référentiel {{ t.gel.gel === 'LIBRE' ? 'modifiable' : t.gel.gel === 'CORRECTION' ? 'en correction encadrée' : 'figé' }}</strong> · {{ t.gel.explication }}</div>
      <div class="cadran section">
        <div class="tete"><strong>Référentiels du CMR</strong> <a class="petit" routerLink="/performance/referentiel">Ouvrir</a></div>
        <div class="corps defilement">
          <table class="tableau">
            <thead><tr><th>Élément</th><th class="num">Actifs</th><th class="num">Brouillon</th><th class="num">Soumis</th><th class="num">Validés</th><th class="num">Obsolètes</th></tr></thead>
            <tbody>
              @for (k of cles(t.referentiel); track k) {
                <tr><td>{{ libelleRef(k) }}</td><td class="num">{{ actifs(t.referentiel[k]) }}</td><td class="num">{{ t.referentiel[k].brouillon }}</td>
                  <td class="num">{{ t.referentiel[k].soumis }}</td><td class="num">{{ t.referentiel[k].valide }}</td><td class="num">{{ t.referentiel[k].obsolete }}</td></tr>
              }
            </tbody>
          </table>
        </div>
      </div>

      <div class="cadran section">
        <div class="tete"><strong>Élaboration du CMR · campagne {{ t.cmr.campagne.exercice }}</strong> <a class="petit" routerLink="/performance/cmr">Ouvrir</a></div>
        <div class="corps defilement">
          <table class="tableau">
            <thead><tr><th>Programme</th><th class="num">Actions</th><th class="num">Indicateurs</th><th class="num">Cibles complètes</th><th class="num">Compléments</th><th class="num">Actions validées</th></tr></thead>
            <tbody>
              @for (p of t.cmr.programmes; track p.id) {
                <tr class="cliquable" [routerLink]="['/performance/cmr', p.id]"><td><strong>{{ p.code }}</strong> {{ p.libelle }}</td>
                  <td class="num">{{ p.nbActions }}</td><td class="num">{{ p.nbIndicateurs }}</td>
                  <td class="num">{{ p.nbCiblesCompletes }}/{{ p.nbIndicateurs }}</td><td class="num">{{ p.nbComplementsComplets }}/{{ p.nbIndicateurs }}</td>
                  <td class="num">{{ p.nbActionsValidees }}/{{ p.nbActions }}</td></tr>
              } @empty { <tr><td colspan="6" class="discret">Aucun programme dans votre périmètre.</td></tr> }
            </tbody>
          </table>
        </div>
      </div>

      <div class="cadran section">
        <div class="tete"><strong>Suivi de la performance · exercice {{ t.exercice }}</strong> <a class="petit" routerLink="/performance/suivi">Ouvrir</a></div>
        <div class="corps defilement">
          <table class="tableau">
            <thead><tr><th>Programme</th><th>Version</th><th class="num">Actions</th><th class="num">Validées</th><th class="num">Appréciées</th><th class="num">Efficaces</th><th class="num">Efficientes</th></tr></thead>
            <tbody>
              @for (s of t.suivi; track s.id) {
                <tr class="cliquable" [routerLink]="['/performance/suivi']" [queryParams]="{ programme: s.id }"><td><strong>{{ s.code }}</strong> {{ s.libelle }}</td>
                  <td>{{ s.version ? s.version.libelle + (s.version.statut === 'OUVERTE' ? ' (ouverte)' : '') : 'aucune version' }}</td>
                  <td class="num">{{ s.nbActions }}</td><td class="num">{{ s.nbValidees }}</td><td class="num">{{ s.appreciees }}</td>
                  <td class="num"><span class="pastille" [class]="couleur(s.efficaces, s.appreciees)">{{ s.efficaces }}/{{ s.appreciees }}</span></td>
                  <td class="num"><span class="pastille" [class]="couleur(s.efficientes, s.appreciees)">{{ s.efficientes }}/{{ s.appreciees }}</span></td></tr>
              } @empty { <tr><td colspan="7" class="discret">Aucun programme dans votre périmètre.</td></tr> }
            </tbody>
          </table>
          <p class="petit discret">Une action est appréciée lorsqu'au moins un de ses indicateurs porte un réalisé et une cible sur le trimestre de la version. Sont comptées les actions au vert sur l'axe :
            efficacité Teff ≥ 100 %, efficience Teff / Tfin ≥ 1 (seuils paramétrables). Le rythme d'exécution (AE engagées, CP consommés) est affiché en contexte dans le suivi, sans être un axe d'appréciation.
            Chaque programme ouvre ses versions de suivi (V1 à V4) ; la clôture de V4 revient au CPROG.</p>
        </div>
      </div>
    } @else if (!erreur()) { <div class="vide">Chargement…</div> }
  </div>
  `
})
export class TableauPerfComponent {
  private api = inject(ApiService);
  tb = signal<TableauBordPerf | null>(null);
  erreur = signal<string | null>(null);

  constructor() {
    this.api.perfTableauDeBord().subscribe({ next: t => this.tb.set(t), error: e => this.erreur.set(messageErreur(e)) });
  }

  cles(r: Record<string, CompteEtats>) { return Object.keys(r); }
  libelleRef(k: string) { return LIBELLES_REF[k] ?? k; }
  actifs(c: CompteEtats) { return c.total - c.obsolete; }
  couleur(n: number, total: number) { return total === 0 ? '' : n === total ? 'VERT' : 'ROUGE'; }
}
