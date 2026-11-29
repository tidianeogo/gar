import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { AvancementVue, PhaseSaisie } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe, PctPipe } from '../../shared/format.pipes';
import { PiecesComponent } from '../../shared/pieces.component';
import { ValidationsHistoComponent } from '../../shared/validations-histo.component';

/** Saisie de l'avancement physique par l'agent physique : taux par phase ou jalons franchis. */
@Component({
  selector: 'seap-saisie-avancement',
  standalone: true,
  imports: [FormsModule, RouterLink, PctPipe, LibellePipe, PiecesComponent, ValidationsHistoComponent],
  template: `
  <div class="page">
    <div class="ariane"><a routerLink="/saisies">Mes saisies</a><span class="sep"></span><span>Avancement physique</span></div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (succes()) { <div class="message succes">{{ succes() }}</div> }
    @if (v(); as d) {
      <div class="entete-page">
        <div>
          <div class="surtitre"><span class="num">06</span>Avancement physique · {{ d.periode }}</div>
          <h1>{{ d.noeud }}</h1>
          <div class="barre-degrade"></div>
          <div class="sous-titre">Statut <span class="pastille" [class]="d.statut">{{ d.statut | libelle }}</span>@if (d.version > 1) { · version {{ d.version }} }@if (d.agent) { · saisi par {{ d.agent }} }</div>
        </div>
        <div class="kpi-saisie">
          <div class="libelle petit discret">APP déclaré</div>
          <div class="grand">{{ appCalcule() | pct }}</div>
          <div class="petit discret">période précédente {{ d.appPrecedent | pct }}</div>
        </div>
      </div>

      @if (!d.phases.length) { <div class="message attention">Le phasage de cet élément n'est pas encore planifié : la saisie n'est pas possible.</div> }
      <div class="section">
        <h3>Phases</h3>
        <p class="petit discret">APP = Σ poids de phase × taux d'achèvement. Après planification, une phase découpée en jalons se mesure par les jalons franchis (mesure vérifiable) ; sinon le taux est estimé.</p>
        @for (ph of d.phases; track ph.phaseId) {
          <div class="phase">
            <div class="tete-phase">
              <div><strong>{{ ph.code }}</strong> {{ ph.libelle }} <small class="discret">· poids {{ ph.poids }} %</small></div>
              <div class="mono">{{ tauxPhase(ph) | pct }} <small class="discret">(avant : {{ ph.tauxPrecedent | pct }})</small></div>
            </div>
            <div class="jauge"><span [style.width.%]="tauxPhase(ph)"></span><i [style.left.%]="ph.tauxPrecedent"></i></div>
            @if (ph.jalons.length) {
              <div class="jalons">
                @for (j of ph.jalons; track j.id) {
                  <label class="jalon" [class.acquis]="j.franchiAvant">
                    <input type="checkbox" [(ngModel)]="j.franchi" [disabled]="!d.modifiable || j.franchiAvant">
                    {{ j.libelle }} <small class="discret">({{ j.poidsDansPhase }} %)@if (j.preuveRequise) { · preuve requise }@if (j.franchiAvant) { · déjà franchi }</small>
                  </label>
                }
              </div>
            } @else {
              <div class="taux">
                <input type="range" min="0" max="100" step="1" [(ngModel)]="ph.taux" [disabled]="!d.modifiable">
                <input type="number" min="0" max="100" step="0.5" [(ngModel)]="ph.taux" [disabled]="!d.modifiable" style="width:90px">
                <span>%</span>
                @if (ph.taux < ph.tauxPrecedent) { <small class="badge-valider">Régression : à justifier</small> }
              </div>
            }
          </div>
        }
      </div>

      <div class="grille-2-egal">
        <div class="section">
          <h3>Commentaire</h3>
          <textarea rows="4" [(ngModel)]="d.commentaire" [disabled]="!d.modifiable" placeholder="Constats terrain, difficultés, justification des écarts…"></textarea>
        </div>
        <div class="section">
          <h3>Pièces justificatives</h3>
          <seap-pieces [pieces]="d.pieces" objetType="AVANCEMENT" [objetId]="d.id" [modifiable]="d.modifiable" (change)="charger()" />
          @if (!d.id && d.modifiable) { <div class="aide">Enregistrez le brouillon pour pouvoir joindre des pièces.</div> }
        </div>
      </div>

      @if (d.validations.length) { <div class="section"><h3>Circuit de validation</h3><seap-validations-histo [validations]="d.validations" /></div> }

      @if (d.modifiable) {
        <div class="actions">
          <button class="btn secondaire" (click)="enregistrer(false)" [disabled]="occupe() || !d.phases.length">Enregistrer le brouillon</button>
          <button class="btn fleche" (click)="enregistrer(true)" [disabled]="occupe() || !d.phases.length">Soumettre pour validation </button>
        </div>
      }
    }
  </div>`,
  styles: [`
    .kpi-saisie { text-align: right; } .grand { font-family: var(--titre); font-size: 40px; font-weight: 300; line-height: 1.1; }
    .phase { border-bottom: 1px solid var(--filet); padding: 14px 0; }
    .tete-phase { display: flex; justify-content: space-between; gap: 12px; margin-bottom: 8px; flex-wrap: wrap; }
    .jalons { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 4px 16px; margin-top: 10px; }
    .jalon { display: flex; gap: 8px; align-items: baseline; font-weight: 400; color: var(--encre); margin: 0; }
    .jalon.acquis { color: var(--encre-3); }
    .taux { display: flex; gap: 12px; align-items: center; margin-top: 10px; } .taux input[type=range] { max-width: 320px; padding: 0; }
  `]
})
export class SaisieAvancementComponent {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  private session = inject(SessionService);
  v = signal<AvancementVue | null>(null);
  erreur = signal<string | null>(null);
  succes = signal<string | null>(null);
  occupe = signal(false);
  private noeudId = this.route.snapshot.paramMap.get('noeudId')!;

  constructor() {
    effect(() => { this.session.periodeId(); this.charger(); });
  }

  charger() {
    this.api.avancement(this.noeudId, this.session.periodeId()).subscribe({ next: d => this.v.set(d), error: e => this.erreur.set(messageErreur(e)) });
  }

  tauxPhase(ph: PhaseSaisie): number {
    if (!ph.jalons.length) return Math.max(0, Math.min(100, Number(ph.taux) || 0));
    return Math.min(100, ph.jalons.filter(j => j.franchi || j.franchiAvant).reduce((s, j) => s + Number(j.poidsDansPhase), 0));
  }

  appCalcule(): number {
    return (this.v()?.phases ?? []).reduce((s, ph) => s + Number(ph.poids) * this.tauxPhase(ph) / 100, 0);
  }

  enregistrer(soumettre: boolean) {
    const d = this.v(); if (!d) return;
    this.occupe.set(true); this.erreur.set(null); this.succes.set(null);
    const f = {
      noeudId: d.noeudId, periodeId: d.periodeId, commentaire: d.commentaire,
      lignes: d.phases.filter(p => !p.jalons.length).map(p => ({ phaseId: p.phaseId, taux: Number(p.taux) || 0 })),
      jalonsFranchis: d.phases.flatMap(p => p.jalons.filter(j => j.franchi || j.franchiAvant).map(j => j.id)),
    };
    this.api.enregistrerAvancement(f).subscribe({
      next: r => {
        if (!soumettre) { this.v.set(r); this.occupe.set(false); this.succes.set('Brouillon enregistré.'); return; }
        this.api.soumettreAvancement(r.id!).subscribe({
          next: s => { this.v.set(s); this.occupe.set(false); this.succes.set('Déclaration soumise au circuit de validation.'); },
          error: e => { this.v.set(r); this.occupe.set(false); this.erreur.set(messageErreur(e)); }
        });
      },
      error: e => { this.occupe.set(false); this.erreur.set(messageErreur(e)); }
    });
  }
}
