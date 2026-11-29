import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { AValider } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { IebPipe, LibellePipe, MontantPipe, PctPipe } from '../../shared/format.pipes';
import { PiecesComponent } from '../../shared/pieces.component';
import { ValidationsHistoComponent } from '../../shared/validations-histo.component';

interface Decision { objetType: string; objetId: string; titre: string; decision: string; motif: string; }

/** Validation : les deux saisies indépendantes côte à côte, avec l'IEB provisoire qui en résulte. */
@Component({
  selector: 'seap-validations',
  standalone: true,
  imports: [FormsModule, RouterLink, PctPipe, IebPipe, MontantPipe, LibellePipe, PiecesComponent, ValidationsHistoComponent],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">07</span>Validation · {{ session.periode()?.libelle }}</div>
        <h1>À valider</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Circuit à {{ session.moi()?.circuitValidation ?? 2 }} niveau(x). Un rejet ou une demande de complément exige un motif, tracé au journal d'audit.</div>
      </div>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (succes()) { <div class="message succes">{{ succes() }}</div> }
    @if (!liste().length) { <div class="vide">Rien à valider pour cette période dans votre périmètre.</div> }
    @for (x of liste(); track x.noeudId) {
      <div class="bloc">
        <div class="tete">
          <div><a [routerLink]="['/noeud', x.noeudId]"><h3>{{ x.code }} · {{ x.libelle }}</h3></a><small class="discret">{{ x.periode }}</small></div>
          <div class="provisoire">
            <span>APP <strong>{{ x.appProvisoire | pct }}</strong></span>
            <span>TCB <strong>{{ x.tcbProvisoire | pct }}</strong></span>
            <span>IEB provisoire <span class="pastille" [class]="x.bandeProvisoire">{{ x.iebProvisoire | ieb }} · {{ x.bandeProvisoire | libelle }}</span></span>
          </div>
        </div>
        <div class="grille-2-egal">
          <div class="cote">
            <h4>Avancement physique</h4>
            @if (x.avancement; as a) {
              <div class="petit"><span class="pastille" [class]="a.statut">{{ a.statut | libelle }}</span> · {{ a.agent }} · APP déclaré <strong>{{ a.appDeclare | pct }}</strong> (avant {{ a.appPrecedent | pct }})</div>
              <table class="tableau petit">
                @for (ph of a.phases; track ph.phaseId) {
                  <tr><td>{{ ph.code }} {{ ph.libelle }}</td><td class="num">{{ ph.poids }} %</td><td class="num">{{ ph.tauxPrecedent | pct:0 }} → <strong>{{ ph.taux | pct:0 }}</strong></td>
                    <td class="petit discret">{{ ph.mode === 'JALONS' ? (nbFranchis(ph) + '/' + ph.jalons.length + ' jalons') : 'estimé' }}</td></tr>
                }
              </table>
              @if (a.commentaire) { <p class="petit">« {{ a.commentaire }} »</p> }
              <seap-pieces [pieces]="a.pieces" />
              <seap-validations-histo [validations]="a.validations" />
              @if (x.peutValiderAvancement && a.id) { <div class="actions">
                <button class="btn ok petit" (click)="ouvrir('AVANCEMENT', a.id, x.code + ' · avancement', 'VALIDE')">Valider</button>
                <button class="btn petit secondaire" (click)="ouvrir('AVANCEMENT', a.id, x.code + ' · avancement', 'A_COMPLETER')">À compléter</button>
                <button class="btn danger petit" (click)="ouvrir('AVANCEMENT', a.id, x.code + ' · avancement', 'REJETE')">Rejeter</button>
              </div> }
            } @else { <div class="vide petit">Aucune déclaration d'avancement soumise.</div> }
          </div>
          <div class="cote">
            <h4>Décaissement</h4>
            @for (dec of x.decaissements; track dec.id) {
              <div class="dec">
                <div class="petit"><span class="pastille" [class]="dec.statut">{{ dec.statut | libelle }}</span> {{ dec.ligneBudget }} · {{ dec.agent }}</div>
                <div class="petit">engagé {{ dec.montantEngage | montant:true }} · liquidé {{ dec.montantLiquide | montant:true }} · payé <strong>{{ dec.montantPaye | montant:true }}</strong>@if (dec.referenceComptable) { · réf. {{ dec.referenceComptable }} }</div>
                <seap-pieces [pieces]="dec.pieces" />
                <seap-validations-histo [validations]="dec.validations" />
                @if (x.peutValiderDecaissement && ['SOUMISE', 'VALIDEE_N1'].includes(dec.statut)) { <div class="actions">
                  <button class="btn ok petit" (click)="ouvrir('DECAISSEMENT', dec.id, x.code + ' · ' + dec.ligneBudget, 'VALIDE')">Valider</button>
                  <button class="btn petit secondaire" (click)="ouvrir('DECAISSEMENT', dec.id, x.code + ' · ' + dec.ligneBudget, 'A_COMPLETER')">À compléter</button>
                  <button class="btn danger petit" (click)="ouvrir('DECAISSEMENT', dec.id, x.code + ' · ' + dec.ligneBudget, 'REJETE')">Rejeter</button>
                </div> }
              </div>
            } @empty { <div class="vide petit">Aucun décaissement soumis.</div> }
          </div>
        </div>
      </div>
    }
  </div>
  @if (decision(); as d) {
    <div class="voile" (click)="decision.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <button class="fermer" (click)="decision.set(null)">×</button>
        <h2>{{ d.decision === 'VALIDE' ? 'Valider' : d.decision === 'REJETE' ? 'Rejeter' : 'Demander un complément' }}</h2>
        <p>{{ d.titre }}</p>
        <div class="champ"><label>Motif {{ d.decision === 'VALIDE' ? '(facultatif)' : '(obligatoire)' }}</label><textarea rows="3" [(ngModel)]="d.motif"></textarea></div>
        <div class="actions">
          <button class="btn" [class.danger]="d.decision === 'REJETE'" [disabled]="d.decision !== 'VALIDE' && !d.motif.trim()" (click)="confirmer(d)">Confirmer</button>
          <button class="btn secondaire" (click)="decision.set(null)">Annuler</button>
        </div>
      </div>
    </div>
  }`,
  styles: [`
    .bloc { border-top: 1px solid var(--filet-fort); padding: 20px 0 28px; }
    .tete { display: flex; justify-content: space-between; gap: 16px; flex-wrap: wrap; margin-bottom: 14px; }
    .tete a:hover { text-decoration: none; }
    .provisoire { display: flex; gap: 18px; align-items: center; flex-wrap: wrap; font-size: 14px; }
    .cote { background: var(--surface); padding: 16px; } .cote h4 { margin-bottom: 8px; }
    .cote .tableau { margin: 8px 0; background: #fff; }
    .dec { border-bottom: 1px solid var(--filet); padding: 8px 0; }
    .actions { margin-top: 10px; }
  `]
})
export class ValidationsComponent {
  private api = inject(ApiService);
  session = inject(SessionService);
  liste = signal<AValider[]>([]);
  erreur = signal<string | null>(null);
  succes = signal<string | null>(null);
  decision = signal<Decision | null>(null);

  constructor() { effect(() => { this.session.periodeId(); this.charger(); }); }

  charger() {
    this.api.aValider(this.session.periodeId()).subscribe({ next: d => this.liste.set(d), error: e => this.erreur.set(messageErreur(e)) });
  }
  nbFranchis(ph: { jalons: { franchi: boolean }[] }) { return ph.jalons.filter(j => j.franchi).length; }

  ouvrir(objetType: string, objetId: string, titre: string, decision: string) {
    this.decision.set({ objetType, objetId, titre, decision, motif: '' });
  }
  confirmer(d: Decision) {
    this.erreur.set(null);
    this.api.decider(d.objetType, d.objetId, d.decision, d.motif || undefined).subscribe({
      next: () => { this.decision.set(null); this.succes.set('Décision enregistrée. Les indicateurs sont recalculés.'); this.charger(); },
      error: e => { this.decision.set(null); this.erreur.set(messageErreur(e)); }
    });
  }
}
