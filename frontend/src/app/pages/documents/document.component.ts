import { DatePipe } from '@angular/common';
import { Component, ElementRef, ViewChild, computed, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../../core/api.service';
import { DocumentVue, EntreeCatalogue, SectionDoc } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';
import { ExplorateurComponent, NoeudExplo } from '../../shared/explorateur.component';

const LIBELLES_SECTION: Record<string, string> = { NON_COMMENCEE: 'Non commencée', BROUILLON: 'Brouillon', SOUMISE: 'Soumise', INTEGREE: 'Intégrée' };

/**
 * E-DOC-02 · Rédaction d'un document (PAP, DPPD, recueil) : plan, sections, tableaux du catalogue, commentaires, contrôles.
 * E-DOC-03 · Validation : actions du document selon le circuit (soumettre, valider, retourner, générer, transmettre) et export.
 * Aucun montant ne se saisit dans le texte (R-DOC-004) : les chiffres viennent des tableaux, lus à la source.
 */
@Component({
  selector: 'gar-document',
  standalone: true,
  imports: [FormsModule, RouterLink, LibellePipe, DatePipe, ExplorateurComponent],
  template: `
  <div class="page">
    @if (doc(); as d) {
      <div class="entete-page">
        <div>
          <div class="ariane"><a [routerLink]="d.typeDocument === 'DPPD' ? '/documents/dppd' : '/documents/pap'">{{ d.typeDocument === 'DPPD' ? 'Élaboration du DPPD' : 'Élaboration des PAP' }}</a>
            <span class="sep"></span><span>{{ d.code }}</span></div>
          <div class="surtitre"><span class="num">E-DOC-02</span>{{ d.typeDocument | libelle }} · campagne {{ d.campagne }}</div>
          <h1>{{ d.titre }}</h1>
          <div class="barre-degrade"></div>
          <div class="sous-titre"><span class="pastille" [class]="d.statut">{{ d.statut | libelle }}</span>
            · gabarit {{ d.gabarit }} · phase de la campagne {{ d.phaseCampagne ? (d.phaseCampagne | libelle) : '—' }}
            @if (d.valideLe) { · validé le {{ d.valideLe | date:'d MMM y à HH:mm' }} }
            @if (d.transmisLe) { · transmis le {{ d.transmisLe | date:'d MMM y' }} }</div>
          @if (d.motif && d.statut === 'BROUILLON') { <div class="petit discret" style="margin-top:6px">Retourné : « {{ d.motif }} »</div> }
        </div>
        <div class="actions" style="flex-wrap:wrap">
          @if (d.droits.soumettre) { <button class="btn" (click)="transition('soumettre')">Soumettre au CPROG</button> }
          @if (d.droits.valider) { <button class="btn ok" (click)="transition('valider')">Valider</button> }
          @if (d.droits.retourner) { <button class="btn secondaire" (click)="transition('retourner', true)">Retourner pour correction</button> }
          @if (d.droits.generer) { <button class="btn" (click)="transition('generer')">Générer le recueil</button> }
          @if (d.droits.transmettre) { <button class="btn" (click)="transition('transmettre')">Transmettre {{ d.typeDocument === 'RECUEIL_PAP' ? 'au MS PLF' : 'à la DPB' }}</button> }
          <button class="btn secondaire" (click)="exporter('pdf')">PDF</button>
          <button class="btn secondaire" (click)="exporter('docx')">Word</button>
        </div>
      </div>
      @if (message()) { <div class="message succes">{{ message() }}</div> }
      @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

      <div class="redaction">
        <!-- plan -->
        <div class="plan-explo">
          <gar-explorateur #plan [racine]="sommaire()" [compact]="true" modeFeuille="selectionner" [selection]="sectionId()" (choisi)="choisirNoeud($event)" />
        </div>

        <!-- section courante -->
        <div>
          @if (d.typeDocument === 'RECUEIL_PAP') {
            <div class="section">
              <h3>PAP du recueil</h3>
              <table class="tableau">
                <thead><tr><th>PAP</th><th>Programme</th><th>Statut</th><th>Validé le</th></tr></thead>
                <tbody>@for (p of d.paps; track p.id) {
                  <tr class="cliquable" [routerLink]="['/documents', p.id]"><td>{{ p.code }}</td><td>{{ p.programme }}</td>
                    <td><span class="pastille" [class]="p.statut">{{ p.statut | libelle }}</span></td><td>{{ p.valideLe ? (p.valideLe | date:'d MMM y') : '—' }}</td></tr>
                }</tbody>
              </table>
            </div>
          }
          @if (section(); as s) {
            <h2 style="margin-bottom:4px">{{ s.numero }}. {{ s.titre }}</h2>
            <p class="petit discret">{{ s.nature | libelle }} · {{ s.obligatoire ? 'obligatoire' : 'facultative' }} · rédacteur :
              <strong>{{ s.redacteur ?? 'non désigné' }}</strong> ({{ s.profilLibelle }})
              @if (s.modifieLe) { · modifiée le {{ s.modifieLe | date:'d MMM y à HH:mm' }} }</p>
            @if (d.droits.reattribuer && s.droits.reattribuer) {
              <div class="champ" style="max-width:380px"><label>Réattribuer la section</label>
                <select [ngModel]="s.redacteurId" (ngModelChange)="reattribuer(s, $event)">
                  <option [ngValue]="null">—</option>
                  @for (r of d.redacteurs; track r.id) { <option [ngValue]="r.id">{{ r.nom }}</option> }
                </select></div>
            }
            @if (s.consigne) { <div class="consigne">{{ s.consigne }}</div> }
            @if (s.signalement) { <div class="message attention">{{ s.signalement }}</div> }

            @if (s.nature !== 'TABLEAU') {
              @if (s.droits.rediger) {
                <div class="barre-outils" role="toolbar" aria-label="Mise en forme">
                  <button type="button" title="Gras" (mousedown)="$event.preventDefault()" (click)="format('bold')"><strong>G</strong></button>
                  <button type="button" title="Italique" (mousedown)="$event.preventDefault()" (click)="format('italic')"><em>I</em></button>
                  <button type="button" title="Souligné" (mousedown)="$event.preventDefault()" (click)="format('underline')"><u>S</u></button>
                  <button type="button" title="Liste à puces" (mousedown)="$event.preventDefault()" (click)="format('insertUnorderedList')">•</button>
                  <button type="button" title="Liste numérotée" (mousedown)="$event.preventDefault()" (click)="format('insertOrderedList')">1.</button>
                  <button type="button" title="Intertitre" (mousedown)="$event.preventDefault()" (click)="format('formatBlock', 'h4')">T</button>
                  <button type="button" title="Paragraphe" (mousedown)="$event.preventDefault()" (click)="format('formatBlock', 'p')">¶</button>
                </div>
                <div #editeur class="editeur" contenteditable="true" (input)="modifie.set(true)"></div>
                <p class="petit discret">Les montants ne se saisissent pas dans le texte (R-DOC-004) : insérez un tableau du catalogue.</p>
              } @else {
                <div class="editeur lecture" [innerHTML]="s.contenu || '<em>Section non rédigée.</em>'"></div>
              }
            }

            @for (t of s.tableaux; track t.id) {
              <div class="tableau-doc">
                <div class="tete-tab">
                  <div><strong>{{ t.code }}</strong> · {{ t.donnees.titre }}<br>
                    <small class="discret">Source : {{ t.donnees.source }}{{ t.versionSource ? ' · ' + t.versionSource : '' }}
                      · {{ t.fige ? 'figé le ' + (t.figeLe | date:'d MMM y') : 'lu le ' + (t.luLe | date:'d MMM y à HH:mm') }}</small></div>
                  <div>
                    @if (t.sourceModifiee) { <span class="pastille ORANGE" title="La source a changé depuis la validation">Source modifiée</span> }
                    @if (s.droits.rediger) { <button class="btn petit lien" (click)="retirerTableau(t.id)">Retirer</button> }
                  </div>
                </div>
                @if (!t.donnees.disponible) {
                  <div class="petit discret" style="padding:10px 12px">{{ t.donnees.message ?? 'Tableau indisponible.' }}</div>
                } @else {
                  <div class="defilement">
                    <table class="tableau">
                      <thead><tr>@for (c of t.donnees.colonnes; track $index) { <th>{{ c }}</th> }</tr></thead>
                      <tbody>
                        @for (l of t.donnees.lignes; track $index) {
                          <tr [class]="'n' + l.niveau">@for (c of l.cellules; track $index) { <td [class.num]="$index > 0 && estNombre(c)">{{ c }}</td> }</tr>
                        } @empty { <tr><td [attr.colspan]="t.donnees.colonnes.length" class="discret">Aucune donnée.</td></tr> }
                      </tbody>
                    </table>
                  </div>
                  @if (t.donnees.message) { <div class="petit discret" style="padding:6px 12px">{{ t.donnees.message }}</div> }
                }
              </div>
            }

            @if (s.droits.rediger && s.nature !== 'TEXTE') {
              <div class="champ" style="display:flex;gap:8px;align-items:flex-end;flex-wrap:wrap">
                <div style="flex:1;min-width:260px"><label>Insérer un tableau du catalogue</label>
                  <select [(ngModel)]="codeTableau">
                    <option [ngValue]="null">—</option>
                    @for (c of d.catalogue; track c.code) { <option [ngValue]="c.code" [disabled]="!c.disponible">{{ c.code }} · {{ c.titre }}{{ c.disponible ? '' : ' (à venir)' }}</option> }
                  </select></div>
                @if (entree()?.parametres?.includes('maille')) {
                  <div><label>Maille</label><select [(ngModel)]="maille"><option value="PROGRAMME">Programme</option><option value="ACTION">Action</option></select></div>
                }
                <button class="btn secondaire" [disabled]="!codeTableau" (click)="ajouterTableau(s)">Insérer</button>
              </div>
            }

            <div class="actions" style="flex-wrap:wrap;margin-top:12px">
              @if (s.droits.rediger && s.nature !== 'TABLEAU') { <button class="btn secondaire" (click)="enregistrer(s)">Enregistrer{{ modifie() ? ' *' : '' }}</button> }
              @if (s.droits.soumettre) { <button class="btn" (click)="transitionSection(s, 'soumettre')">Soumettre la section</button> }
              @if (s.droits.integrer) { <button class="btn ok" (click)="transitionSection(s, 'integrer')">Intégrer</button> }
              @if (s.droits.renvoyer) { <button class="btn lien" (click)="transitionSection(s, 'renvoyer', true)">Renvoyer au rédacteur</button> }
            </div>
          } @else if (d.typeDocument !== 'RECUEIL_PAP') { <div class="vide">Choisissez une section dans le plan.</div> }
        </div>

        <!-- volet : contrôles, alertes, commentaires -->
        <aside class="volet">
          <div class="bloc">
            <h4>Contrôles</h4>
            @for (c of d.controles; track c.code) {
              <div class="controle" [class.ok]="c.satisfait" [class.ko]="!c.satisfait" [class]="c.niveau">
                <span class="marque">{{ c.satisfait ? '✓' : c.niveau === 'BLOQUANT' ? '✕' : '!' }}</span>
                <span><strong>{{ c.code }}</strong> {{ c.libelle }}</span>
              </div>
            } @empty { <span class="discret">Aucun contrôle.</span> }
          </div>
          @if (d.alertes.length) {
            <div class="bloc">
              <h4>Sources modifiées</h4>
              @for (a of d.alertes; track $index) {
                <div class="petit" style="margin-bottom:6px"><strong>§ {{ a.section }}</strong> · {{ a.tableau }} : la source a changé depuis le {{ a.figeLe | date:'d MMM y' }}.</div>
              }
            </div>
          }
          <div class="bloc">
            <h4>Commentaires</h4>
            @for (c of commentaires(); track c.id) {
              <div class="commentaire" [class]="c.statut">
                <div class="petit"><strong>{{ c.auteur }}</strong>{{ c.casquette ? ' (' + c.casquette + ')' : '' }} · {{ c.creeLe | date:'d MMM, HH:mm' }}
                  @if (c.evenement) { · <em>{{ c.evenement }}</em> }</div>
                <div>{{ c.texte }}</div>
                @if (c.statut !== 'TRAITE') { <button class="btn petit lien" (click)="traiter(c.id)">Marquer traité</button> } @else { <small class="discret">Traité</small> }
              </div>
            } @empty { <span class="discret">Aucun commentaire {{ section() ? 'sur cette section' : '' }}.</span> }
            @if (d.droits.commenter) {
              <textarea rows="2" [(ngModel)]="nouveauCommentaire" placeholder="Commenter {{ section() ? 'la section ' + section()!.numero : 'le document' }}" style="margin-top:8px"></textarea>
              <button class="btn petit secondaire" style="margin-top:6px" [disabled]="!nouveauCommentaire.trim()" (click)="commenter()">Publier</button>
            }
          </div>
        </aside>
      </div>
    } @else if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @else { <div class="vide">Chargement…</div> }
  </div>`
})
export class DocumentComponent {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  @ViewChild('editeur') set editeurRef(e: ElementRef<HTMLDivElement> | undefined) {
    this.editeur = e;
    // Le contenu n'est injecté qu'au changement de section : pas de réécriture pendant la frappe.
    if (e && this.contenuAInjecter !== null) { e.nativeElement.innerHTML = this.contenuAInjecter; this.contenuAInjecter = null; }
  }
  private editeur?: ElementRef<HTMLDivElement>;
  private contenuAInjecter: string | null = null;
  private id = '';
  private plan = viewChild<ExplorateurComponent>('plan');

  /**
   * Sommaire en table des matières : les sections répétées (4.1, 4.2… une par action ou par programme) sont regroupées
   * sous leur chapitre, dans lequel on descend ; les autres sections s'ouvrent directement.
   */
  sommaire = computed<NoeudExplo>(() => {
    const d = this.doc();
    const racine: NoeudExplo = { id: 'sommaire', titre: 'Sommaire', nbEnfants: 0, enfants: [] };
    if (!d) return racine;
    const feuille = (s: SectionDoc, titre = s.titre): NoeudExplo => ({
      id: s.id, code: s.numero, titre, nbEnfants: 0, enfants: [], donnee: s,
      sousTitre: (s.redacteur ?? s.profilLibelle) + (s.aRelire ? ' · à relire' : ''),
      pastille: { classe: s.statut, libelle: LIBELLES_SECTION[s.statut] ?? s.statut },
    });
    const enfants: NoeudExplo[] = [];
    const groupes = new Map<string, NoeudExplo>();
    for (const s of d.sections) {
      const chapitre = s.numero.includes('.') ? s.numero.split('.')[0] : null;
      if (!chapitre) { enfants.push(feuille(s)); continue; }
      const [tete, ...reste] = s.titre.split(' — ');
      let g = groupes.get(chapitre);
      if (!g) {
        const chapeau = enfants.find(x => x.code === chapitre);
        g = { id: 'chapitre-' + chapitre, code: chapitre, titre: chapeau?.titre ?? tete, nbEnfants: 0, enfants: chapeau ? [{ ...chapeau, titre: 'Introduction du chapitre' }] : [] };
        if (chapeau) enfants.splice(enfants.indexOf(chapeau), 1, g); else enfants.push(g);
        groupes.set(chapitre, g);
      }
      g.enfants!.push(feuille(s, reste.length ? reste.join(' — ') : s.titre));
    }
    for (const g of groupes.values()) {
      g.nbEnfants = g.enfants!.length;
      const faites = g.enfants!.filter(x => ['INTEGREE', 'SOUMISE'].includes((x.donnee as SectionDoc).statut)).length;
      g.sousTitre = `${faites}/${g.nbEnfants} soumises ou intégrées`;
    }
    return { ...racine, nbEnfants: enfants.length, enfants };
  });

  choisirNoeud(n: NoeudExplo) { const s = n.donnee as SectionDoc | undefined; if (s) this.choisir(s); }

  /** Ouvre dans le sommaire le chapitre qui contient la section choisie. */
  private ouvrirChapitre(s: SectionDoc) {
    const g = this.sommaire().enfants?.find(x => x.enfants?.some(e => e.id === s.id));
    const p = this.plan();
    if (p) setTimeout(() => p.aller(g ? [g.id] : []));
  }

  doc = signal<DocumentVue | null>(null);
  sectionId = signal<string | null>(null);
  section = computed(() => this.doc()?.sections.find(s => s.id === this.sectionId()) ?? null);
  commentaires = computed(() => (this.doc()?.commentaires ?? []).filter(c => (c.sectionId ?? null) === (this.sectionId() ?? null)));
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  modifie = signal(false);
  nouveauCommentaire = '';
  codeTableau: string | null = null;
  maille = 'PROGRAMME';

  constructor() {
    this.route.paramMap.subscribe(m => { this.id = m.get('id')!; this.sectionId.set(null); this.charger(); });
  }

  entree(): EntreeCatalogue | undefined { return this.doc()?.catalogue.find(c => c.code === this.codeTableau); }
  estNombre(c: string) { return /^[-−]?[\d\s  ,.]+%?$/.test(c ?? ''); }

  charger(garderSection = true) {
    this.api.document(this.id).subscribe({
      next: d => {
        this.doc.set(d);
        const s = (garderSection && d.sections.find(x => x.id === this.sectionId())) || d.sections.find(x => x.droits.rediger) || d.sections[0];
        if (s && s.id !== this.sectionId()) { this.choisir(s, false); this.ouvrirChapitre(s); }
        else if (s && !this.modifie()) this.injecter(s);
      },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  choisir(s: SectionDoc, confirmer = true) {
    if (confirmer && this.modifie() && !confirm('Des modifications ne sont pas enregistrées. Changer de section quand même ?')) return;
    this.sectionId.set(s.id);
    this.codeTableau = null;
    this.injecter(s);
  }

  private injecter(s: SectionDoc) {
    this.modifie.set(false);
    if (this.editeur) this.editeur.nativeElement.innerHTML = s.contenu ?? '';
    else this.contenuAInjecter = s.contenu ?? '';
  }

  format(cmd: string, val?: string) { document.execCommand(cmd, false, val); this.modifie.set(true); }

  enregistrer(s: SectionDoc, ensuite?: () => void) {
    const html = this.editeur?.nativeElement.innerHTML ?? '';
    this.api.enregistrerSection(s.id, html).subscribe({
      next: () => { this.modifie.set(false); ensuite ? ensuite() : this.ok(`§ ${s.numero} enregistrée`); },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  transitionSection(s: SectionDoc, quoi: string, avecMotif = false) {
    const motif = avecMotif ? prompt('Motif du renvoi') : undefined;
    if (avecMotif && !motif) return;
    const go = () => this.api.transitionSection(s.id, quoi, motif ?? undefined).subscribe({
      next: () => this.ok(`§ ${s.numero} : ${({ soumettre: 'soumise', integrer: 'intégrée', renvoyer: 'renvoyée au rédacteur' } as Record<string, string>)[quoi]}`),
      error: e => this.erreur.set(messageErreur(e))
    });
    if (quoi === 'soumettre' && this.modifie()) this.enregistrer(s, go); else go();
  }

  reattribuer(s: SectionDoc, utilisateurId: string | null) {
    if (!utilisateurId) return;
    this.api.reattribuerSection(s.id, utilisateurId).subscribe({ next: () => this.ok(`§ ${s.numero} réattribuée`), error: e => this.erreur.set(messageErreur(e)) });
  }

  ajouterTableau(s: SectionDoc) {
    if (!this.codeTableau) return;
    const parametres: Record<string, string> = this.entree()?.parametres?.includes('maille') ? { maille: this.maille } : {};
    this.api.ajouterTableau(s.id, this.codeTableau, parametres).subscribe({
      next: () => { this.codeTableau = null; this.ok('Tableau inséré'); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  retirerTableau(id: string) {
    this.api.retirerTableau(id).subscribe({ next: () => this.ok('Tableau retiré'), error: e => this.erreur.set(messageErreur(e)) });
  }

  transition(quoi: string, avecMotif = false) {
    const motif = avecMotif ? prompt('Motif du retour pour correction') : undefined;
    if (avecMotif && !motif) return;
    this.api.transitionDocument(this.id, quoi, motif ?? undefined).subscribe({
      next: d => {
        const libelles: Record<string, string> = { soumettre: 'soumis au CPROG', valider: 'validé, tableaux figés', retourner: 'retourné pour correction', generer: 'recueil généré', transmettre: 'transmis' };
        this.ok(`${d.code} ${libelles[quoi] ?? quoi}`);
      },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  commenter() {
    const texte = this.nouveauCommentaire.trim();
    if (!texte) return;
    this.api.commenterDocument(this.id, this.sectionId(), texte).subscribe({
      next: () => { this.nouveauCommentaire = ''; this.ok('Commentaire publié'); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  traiter(id: string) {
    this.api.traiterCommentaire(id).subscribe({ next: () => this.ok('Commentaire traité'), error: e => this.erreur.set(messageErreur(e)) });
  }

  exporter(format: 'pdf' | 'docx') {
    this.api.exportDocument(this.id, format).subscribe({
      next: r => {
        const cd = r.headers.get('Content-Disposition') ?? '';
        const nom = decodeURIComponent(/filename\*=UTF-8''([^;]+)/.exec(cd)?.[1] ?? /filename="?([^";]+)/.exec(cd)?.[1] ?? `${this.doc()?.code}.${format}`);
        const url = URL.createObjectURL(r.body!);
        const a = document.createElement('a');
        a.href = url; a.download = nom; a.click();
        setTimeout(() => URL.revokeObjectURL(url), 2000);
      },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  private ok(m: string) { this.erreur.set(null); this.message.set(m); this.charger(); setTimeout(() => this.message.set(null), 4000); }
}
