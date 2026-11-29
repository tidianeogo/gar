import { DatePipe } from '@angular/common';
import { Component, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { ComiteVue, ComitesNoeud, ReunionVue } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe, PctPipe, frequence } from '../../shared/format.pipes';
import { PiecesComponent } from '../../shared/pieces.component';

interface ReunionEdit { id: string; statut: string; dateTenue: string | null; lieu: string; ordreDuJour: string; decisions: string; nbParticipants: number | null; }

/** Onglet « Gouvernance » d'un nœud : comités, calendrier des réunions, documents obligatoires, régularité. */
@Component({
  selector: 'seap-gouvernance-noeud',
  standalone: true,
  imports: [FormsModule, DatePipe, PctPipe, LibellePipe, PiecesComponent],
  template: `
  @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
  @if (info()) { <div class="message succes">{{ info() }}</div> }
  @if (g(); as g) {
    @if (!g.comites.length) {
      <div class="vide">Aucun comité n'est rattaché à cet élément.
        @if (!g.typesPossibles.length) { Aucun type de comité n'est paramétré pour ce niveau. }</div>
    }
    @for (c of g.comites; track c.id) {
      <div class="section comite">
        <div class="tete">
          <div>
            <div class="surtitre-petit">{{ c.typeLibelle }} · réunion {{ freq(c.frequenceMois) }}</div>
            <h3>{{ c.libelle }} @if (!c.actif) { <span class="pastille DESACTIVE">Inactif</span> }</h3>
            <div class="petit discret">
              @if (c.president) { Présidence : {{ c.president }} · } @if (c.secretariat) { Secrétariat : {{ c.secretariat }} · } installé le {{ c.dateInstallation | date:'d MMM y' }}
            </div>
          </div>
          <div class="regularite">
            <div class="taux" [class.faible]="(c.tauxRegularite ?? 100) < seuil() / 2" [class.moyen]="(c.tauxRegularite ?? 100) >= seuil() / 2 && (c.tauxRegularite ?? 100) < seuil()">{{ c.tauxRegularite | pct:0 }}</div>
            <div class="petit discret">régularité · {{ c.reunionsConformes }} / {{ c.reunionsAttendues }} réunion(s) conforme(s)</div>
            @if (c.prochaineReunion) { <div class="petit">Prochaine : {{ c.prochaineReunion | date:'d MMM y' }}</div> }
          </div>
        </div>
        <div class="petit docs-oblig">Documents obligatoires (délai {{ c.delaiCrJours }} j après la tenue) :
          @for (d of c.documentsObligatoires; track d) { <span class="doc">{{ d | libelle }}</span> }</div>

        <table class="tableau reunions">
          <thead><tr><th>Date</th><th>Statut</th><th>Conformité</th><th>Documents</th><th></th></tr></thead>
          <tbody>
            @for (r of c.reunions; track r.id) {
              <tr>
                <td class="nowrap">{{ (r.dateTenue ?? r.datePrevue) | date:'d MMM y' }}@if (r.dateTenue && r.dateTenue !== r.datePrevue) { <br><small class="discret">prévue le {{ r.datePrevue | date:'d MMM' }}</small> }</td>
                <td><span class="pastille" [class]="r.enRetard ? 'RETARD' : r.statut">{{ r.enRetard ? 'Non tenue (date passée)' : (r.statut | libelle) }}</span></td>
                <td>@if (r.statut === 'TENUE') {
                    @if (r.conforme) { <span class="pastille CONFORME">Conforme</span> }
                    @else { <span class="pastille INCOMPLETE">Incomplète</span><br><small class="discret">manque : @for (d of r.documentsManquants; track d) { {{ d | libelle }}@if (!$last) {, } }</small> }
                  }</td>
                <td class="petit">{{ r.pieces.length }} document(s)</td>
                <td class="nowrap"><button class="btn lien petit" (click)="basculer(r)">{{ ouverte() === r.id ? 'fermer' : 'détail' }}</button></td>
              </tr>
              @if (ouverte() === r.id) {
                <tr class="detail-ligne"><td colspan="5">
                  @if (c.peutGerer && edit(); as e) {
                    <div class="grille-form">
                      <div class="champ"><label>Statut</label><select [(ngModel)]="e.statut">@for (s of statuts; track s) { <option [value]="s">{{ s | libelle }}</option> }</select></div>
                      @if (e.statut === 'TENUE') { <div class="champ"><label>Tenue le</label><input type="date" [(ngModel)]="e.dateTenue"></div>
                        <div class="champ"><label>Participants</label><input type="number" min="0" [(ngModel)]="e.nbParticipants"></div> }
                      <div class="champ"><label>Lieu</label><input [(ngModel)]="e.lieu"></div>
                      <div class="champ" style="grid-column:1/-1"><label>Ordre du jour</label><textarea rows="2" [(ngModel)]="e.ordreDuJour"></textarea></div>
                      <div class="champ" style="grid-column:1/-1"><label>Décisions et recommandations</label><textarea rows="2" [(ngModel)]="e.decisions"></textarea></div>
                    </div>
                    <div class="actions"><button class="btn petit" (click)="enregistrerReunion()">Enregistrer</button>
                      @if (r.statut === 'PLANIFIEE' && !r.pieces.length) { <button class="btn petit lien" (click)="supprimerReunion(r)">Supprimer</button> }</div>
                  } @else {
                    @if (r.ordreDuJour) { <p class="petit pre"><strong>Ordre du jour</strong><br>{{ r.ordreDuJour }}</p> }
                    @if (r.decisions) { <p class="petit pre"><strong>Décisions</strong><br>{{ r.decisions }}</p> }
                  }
                  <h4 style="margin-top:12px">Documents</h4>
                  <seap-pieces [pieces]="r.pieces" objetType="REUNION" [objetId]="r.id" [modifiable]="c.peutGerer && r.statut !== 'ANNULEE'"
                               [categories]="categoriesPour(c)" (change)="charger()" />
                </td></tr>
              }
            }
            @if (!c.reunions.length) { <tr><td colspan="5" class="discret">Aucune réunion enregistrée.</td></tr> }
          </tbody>
        </table>
        @if (c.peutGerer) {
          <div class="actions" style="margin-top:10px">
            <input type="date" class="mini-date" [(ngModel)]="nouvelleDate[c.id]">
            <button class="btn secondaire petit" [disabled]="!nouvelleDate[c.id]" (click)="planifier(c)">Planifier une réunion</button>
            <button class="btn lien petit" (click)="calendrier(c)">Planifier le reste de l'année ({{ freq(c.frequenceMois) }})</button>
            <button class="btn lien petit" (click)="reglages.set(reglages() === c.id ? null : c.id)">Réglages du comité</button>
          </div>
          @if (reglages() === c.id) {
            <div class="carte surface" style="margin-top:10px">
              <div class="grille-form">
                <div class="champ"><label>Libellé</label><input [(ngModel)]="c.libelle"></div>
                <div class="champ"><label>Fréquence</label><select [(ngModel)]="c.frequenceMois">@for (f of [1, 2, 3, 4, 6, 12]; track f) { <option [ngValue]="f">{{ freq(f) }}</option> }</select></div>
                <div class="champ"><label>Délai des documents (jours)</label><input type="number" min="0" [(ngModel)]="c.delaiCrJours"></div>
                <div class="champ"><label>Présidence</label><input [(ngModel)]="c.president"></div>
                <div class="champ"><label>Secrétariat</label><input [(ngModel)]="c.secretariat"></div>
                <div class="champ"><label>Installé le</label><input type="date" [(ngModel)]="c.dateInstallation"></div>
                <div class="champ" style="grid-column:1/-1"><label>Membres</label><input [(ngModel)]="c.membres"></div>
              </div>
              <label>Documents obligatoires</label>
              <div class="docs">@for (d of catalogue(); track d[0]) { <label style="font-weight:400"><input type="checkbox" [checked]="c.documentsObligatoires.includes(d[0])" (change)="basculerDoc(c, d[0])"> {{ d[1] }}</label> }</div>
              <div class="actions" style="margin-top:10px">
                <label style="font-weight:400"><input type="checkbox" [(ngModel)]="c.actif"> actif</label>
                <button class="btn petit" (click)="enregistrerComite(c)">Enregistrer</button>
              </div>
            </div>
          }
        }
      </div>
    }

    @if (g.peutGerer && g.typesPossibles.length) {
      <div class="carte surface">
        <h4>Créer un comité</h4>
        <div class="actions">
          <select [(ngModel)]="nouveauType" style="max-width:260px">@for (t of g.typesPossibles; track t.id) { <option [value]="t.code">{{ t.libelle }} ({{ freq(t.frequenceMois) }})</option> }</select>
          <input style="max-width:320px" placeholder="Libellé (facultatif)" [(ngModel)]="nouveauLibelle">
          <input style="max-width:260px" placeholder="Présidence" [(ngModel)]="nouveauPresident">
          <button class="btn secondaire petit" [disabled]="!nouveauType" (click)="creer()">Créer</button>
        </div>
        <p class="aide">La fréquence et les documents obligatoires sont repris du paramétrage du type ; ils restent ajustables pour ce comité.</p>
      </div>
    }
  } @else { <p class="discret">Chargement…</p> }`,
  styles: [`
    .comite .tete { display: flex; justify-content: space-between; gap: 16px; flex-wrap: wrap; }
    .surtitre-petit { font-size: 12px; letter-spacing: .1em; text-transform: uppercase; color: var(--encre-3); }
    .regularite { text-align: right; min-width: 200px; }
    .regularite .taux { font-family: var(--titre); font-size: 34px; font-weight: 300; line-height: 1; }
    .taux.faible { color: var(--critique); } .taux.moyen { color: var(--vigilance); }
    .docs-oblig { margin: 8px 0 12px; } .doc { display: inline-block; border: 1px solid var(--filet-fort); padding: 0 6px; margin: 2px 4px 2px 0; font-size: 12px; }
    .docs { display: flex; flex-wrap: wrap; gap: 6px 18px; margin-top: 6px; }
    .detail-ligne > td { background: var(--surface); padding: 14px; }
    .pre { white-space: pre-line; } .mini-date { width: 160px; }
  `]
})
export class GouvernanceNoeudComponent implements OnChanges {
  private api = inject(ApiService);
  private session = inject(SessionService);
  @Input({ required: true }) noeudId!: string;
  @Input() periodeId: string | null = null;
  g = signal<ComitesNoeud | null>(null);
  erreur = signal<string | null>(null);
  info = signal<string | null>(null);
  ouverte = signal<string | null>(null);
  edit = signal<ReunionEdit | null>(null);
  reglages = signal<string | null>(null);
  catalogue = signal<[string, string][]>([]);
  statuts = ['PLANIFIEE', 'TENUE', 'REPORTEE', 'ANNULEE'];
  nouvelleDate: Record<string, string> = {};
  nouveauType = '';
  nouveauLibelle = '';
  nouveauPresident = '';
  freq = frequence;
  seuil = () => this.session.moi()?.seuilRegularite ?? 80;

  constructor() { this.api.referentielGouvernance().subscribe({ next: r => this.catalogue.set(Object.entries(r.documents)) }); }

  ngOnChanges() { this.charger(); }

  charger() {
    this.api.comites(this.noeudId, this.periodeId).subscribe({
      next: g => { this.g.set(g); if (!this.nouveauType && g.typesPossibles.length) this.nouveauType = g.typesPossibles[0].code; },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  private ok(m: string) { this.info.set(m); this.erreur.set(null); setTimeout(() => this.info.set(null), 4000); this.charger(); }
  private ko = (e: unknown) => { this.erreur.set(messageErreur(e)); this.info.set(null); };

  categoriesPour(c: ComiteVue) {
    const autres = this.catalogue().map(d => d[0]).filter(d => !c.documentsObligatoires.includes(d));
    return [...c.documentsObligatoires, ...autres];
  }

  basculer(r: ReunionVue) {
    if (this.ouverte() === r.id) { this.ouverte.set(null); return; }
    this.ouverte.set(r.id);
    this.edit.set({ id: r.id, statut: r.statut, dateTenue: r.dateTenue ?? (r.datePrevue <= new Date().toISOString().slice(0, 10) ? r.datePrevue : null),
      lieu: r.lieu ?? '', ordreDuJour: r.ordreDuJour ?? '', decisions: r.decisions ?? '', nbParticipants: r.nbParticipants });
  }

  enregistrerReunion() {
    const e = this.edit(); if (!e) return;
    this.api.modifierReunion(e.id, { statut: e.statut, dateTenue: e.statut === 'TENUE' ? e.dateTenue : null, lieu: e.lieu, ordreDuJour: e.ordreDuJour,
      decisions: e.decisions, nbParticipants: e.nbParticipants }).subscribe({ next: () => this.ok('Réunion enregistrée. La régularité est recalculée.'), error: this.ko });
  }
  supprimerReunion(r: ReunionVue) { this.api.supprimerReunion(r.id).subscribe({ next: () => { this.ouverte.set(null); this.ok('Réunion supprimée.'); }, error: this.ko }); }

  planifier(c: ComiteVue) {
    this.api.planifierReunion(c.id, { datePrevue: this.nouvelleDate[c.id] }).subscribe({ next: () => { this.nouvelleDate[c.id] = ''; this.ok('Réunion planifiée.'); }, error: this.ko });
  }
  calendrier(c: ComiteVue) {
    this.api.genererCalendrier(c.id).subscribe({ next: r => this.ok(r.reunionsPlanifiees ? `${r.reunionsPlanifiees} réunion(s) planifiée(s).` : 'Le calendrier de l\'année est déjà couvert.'), error: this.ko });
  }
  basculerDoc(c: ComiteVue, d: string) {
    c.documentsObligatoires = c.documentsObligatoires.includes(d) ? c.documentsObligatoires.filter(x => x !== d) : [...c.documentsObligatoires, d];
  }
  enregistrerComite(c: ComiteVue) {
    this.api.modifierComite(c.id, { libelle: c.libelle, frequenceMois: Number(c.frequenceMois), delaiCrJours: Number(c.delaiCrJours), president: c.president,
      secretariat: c.secretariat, membres: c.membres, dateInstallation: c.dateInstallation, actif: c.actif, documentsObligatoires: c.documentsObligatoires })
      .subscribe({ next: () => { this.reglages.set(null); this.ok('Comité enregistré.'); }, error: this.ko });
  }
  creer() {
    this.api.creerComite(this.noeudId, { typeCode: this.nouveauType, libelle: this.nouveauLibelle || null, president: this.nouveauPresident || null })
      .subscribe({ next: () => { this.nouveauLibelle = ''; this.nouveauPresident = ''; this.ok('Comité créé. Planifiez ses réunions.'); }, error: this.ko });
  }
}
