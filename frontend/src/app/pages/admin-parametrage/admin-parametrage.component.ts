import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { Incompatibilite, ModeleVue, NiveauVue, ParametreVue, Periode, RoleRef, TypeComiteVue } from '../../core/modeles';
import { SessionService } from '../../core/session.service';
import { LibellePipe, frequence } from '../../shared/format.pipes';

const CHOIX: Record<string, string> = {
  PAYE: 'Payé', LIQUIDE: 'Liquidé', ENGAGE: 'Engagé', REVISE: 'Budget révisé', INITIAL: 'Budget initial',
  STRATEGIQUE: 'Poids stratégique (+ APP budgétaire pour l\'IEB)', BUDGETAIRE: 'Budget uniquement',
  MOIS: 'Mensuelle', TRIMESTRE: 'Trimestrielle', SEMESTRE: 'Semestrielle', FEUILLE: 'Niveau le plus bas de l\'arbre',
  PRORATA: 'Au prorata des poids des livrables validés', ECHEANCE: 'Blocage par les livrables échus seulement', DESACTIVE: 'Aucun contrôle',
};

type Onglet = 'parametres' | 'niveaux' | 'modeles' | 'gouvernance' | 'periodes' | 'incompatibilites';
interface TypeEdit { id: string | null; code: string; libelle: string; niveauRang: number; frequenceMois: number; documents: Record<string, boolean>; delaiCrJours: number; actif: boolean; }
interface Edition { p: ParametreVue; valeur: any; }

/** Module d'administration fonctionnelle : règles de calcul, niveaux de l'arbre, modèles de phasage, périodes, incompatibilités. */
@Component({
  selector: 'seap-admin-parametrage',
  standalone: true,
  imports: [FormsModule, LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">A2</span>Administration fonctionnelle</div>
        <h1>Paramétrage</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Chaque modification est versionnée et tracée au journal d'audit. Les changements de règles de calcul déclenchent un recalcul.</div>
      </div>
    </div>
    <div class="onglets">
      <button [class.actif]="onglet() === 'parametres'" (click)="onglet.set('parametres')">Règles de calcul</button>
      <button [class.actif]="onglet() === 'niveaux'" (click)="onglet.set('niveaux')">Niveaux de l'arbre</button>
      <button [class.actif]="onglet() === 'modeles'" (click)="onglet.set('modeles')">Modèles de phasage</button>
      <button [class.actif]="onglet() === 'gouvernance'" (click)="onglet.set('gouvernance')">Gouvernance</button>
      <button [class.actif]="onglet() === 'periodes'" (click)="onglet.set('periodes')">Périodes</button>
      <button [class.actif]="onglet() === 'incompatibilites'" (click)="onglet.set('incompatibilites')">Incompatibilités de rôles</button>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (info()) { <div class="message succes">{{ info() }}</div> }

    @switch (onglet()) {
      @case ('parametres') {
        <div class="message attention">Les paramètres marqués <span class="badge-valider">Choix par défaut à valider</span> sont des options de conception retenues par défaut en attendant votre arbitrage.</div>
        @for (p of parametres(); track p.cle) {
          <div class="param">
            <div class="param-texte">
              <h4>{{ p.libelle }} @if (p.aValider) { <span class="badge-valider">Choix par défaut à valider</span> }</h4>
              <p class="petit discret">{{ p.description }}</p>
              @if (p.modifiePar) { <small class="tres-discret">v{{ p.version }} · modifié par {{ p.modifiePar }} le {{ p.modifieLe | date:'d MMM y HH:mm' }}</small> }
            </div>
            <div class="param-valeur">
              @if (edition()?.p?.cle === p.cle) {
                @switch (p.type) {
                  @case ('SEUILS') {
                    <div class="seuils">
                      <div><label>Vigilance</label><input type="number" step="0.01" [(ngModel)]="edition()!.valeur.vigilance"></div>
                      <div><label>Aligné</label><input type="number" step="0.01" [(ngModel)]="edition()!.valeur.aligne"></div>
                      <div><label>Haut</label><input type="number" step="0.01" [(ngModel)]="edition()!.valeur.haut"></div>
                    </div>
                  }
                  @case ('CHOIX') { <select [(ngModel)]="edition()!.valeur">@for (o of options(p); track o) { <option [value]="o">{{ choix(o) }}</option> }</select> }
                  @case ('BOOLEEN') { <label style="font-weight:400"><input type="checkbox" [(ngModel)]="edition()!.valeur"> activé</label> }
                  @default { <input type="number" [(ngModel)]="edition()!.valeur"> }
                }
                <div class="actions" style="margin-top:8px"><button class="btn petit" (click)="enregistrerParametre()">Enregistrer</button><button class="btn petit lien" (click)="edition.set(null)">Annuler</button></div>
              } @else {
                <div class="valeur">{{ affiche(p) }}</div>
                @if (p.modifie) { <small class="discret">défaut : {{ afficheBrut(p.valeurDefaut, p.type) }}</small> }
                <div><button class="btn petit secondaire" (click)="editer(p)">Modifier</button></div>
              }
            </div>
          </div>
        }
      }
      @case ('niveaux') {
        <p class="discret">Les libellés s'adaptent au type d'organisation (Programme / Action / Activité, Axe / Projet / Lot…). Le niveau le plus bas porte les phases et les saisies.</p>
        <table class="tableau">
          <thead><tr><th>Rang</th><th>Code</th><th>Libellé</th><th>Pluriel</th><th>Saisie</th><th></th></tr></thead>
          <tbody>
          @for (n of niveaux(); track n.id) {
            <tr>
              <td>{{ n.rang }}</td>
              <td><input [(ngModel)]="n.code" style="max-width:140px"></td>
              <td><input [(ngModel)]="n.libelle"></td>
              <td><input [(ngModel)]="n.libellePluriel"></td>
              <td>@if (n.porteSaisie) { <span class="pastille ACTIF">Porte les saisies</span> }</td>
              <td class="nowrap"><button class="btn petit secondaire" (click)="renommerNiveau(n)">Enregistrer</button>
                @if (!n.utilise) { <button class="btn petit lien" (click)="supprimerNiveau(n)">Supprimer</button> }</td>
            </tr>
          }
          </tbody>
        </table>
        <div class="carte surface" style="margin-top:20px; max-width:640px">
          <h4 style="margin-bottom:10px">Ajouter un niveau (sous le plus bas)</h4>
          <div class="grille-form">
            <div class="champ"><label>Code</label><input [(ngModel)]="nouveauNiveau.code"></div>
            <div class="champ"><label>Libellé</label><input [(ngModel)]="nouveauNiveau.libelle"></div>
            <div class="champ"><label>Pluriel</label><input [(ngModel)]="nouveauNiveau.libellePluriel"></div>
          </div>
          <button class="btn" (click)="ajouterNiveau()" [disabled]="!nouveauNiveau.code || !nouveauNiveau.libelle">Ajouter</button>
        </div>
      }
      @case ('modeles') {
        <p class="discret">Poids des phases P1 à P4 selon la nature du projet (somme = 100 %). Un élément de saisie choisit son modèle ; les poids restent ajustables élément par élément.</p>
        <div class="grille-2-egal">
          @for (m of modeles(); track m.id) {
            <div class="carte">
              <div class="actions" style="justify-content:space-between"><h3>{{ m.libelle }}</h3><span class="pastille" [class]="m.actif ? 'ACTIF' : 'DESACTIVE'">{{ m.actif ? 'Actif' : 'Inactif' }}</span></div>
              <table class="tableau" style="margin-top:10px">
                @for (ph of m.phases; track $index) {
                  <tr><td>{{ ph.code }}</td><td>{{ ph.libelle }} <small class="discret">· {{ ph.etape }}</small></td><td class="num"><input type="number" [(ngModel)]="ph.poids" style="width:80px"> %</td></tr>
                }
                <tr><td></td><td class="droite"><strong>Total</strong></td><td class="num" [class.erreur-txt]="total(m) !== 100"><strong>{{ total(m) }} %</strong></td></tr>
              </table>
              <div class="actions" style="margin-top:10px">
                <button class="btn petit" [disabled]="total(m) !== 100" (click)="enregistrerModele(m)">Enregistrer</button>
                <label style="font-weight:400; margin:0"><input type="checkbox" [(ngModel)]="m.actif"> actif</label>
              </div>
            </div>
          }
        </div>
        <button class="btn secondaire" style="margin-top:20px" (click)="nouveauModele()">+ Nouveau modèle</button>
      }
      @case ('gouvernance') {
        <p class="discret">Types de comités : niveau de l'arbre où ils siègent, fréquence de réunion et documents obligatoires par défaut (chaque comité peut les ajuster). Une réunion est conforme quand elle est tenue et que tous ses documents obligatoires sont déposés dans le délai.</p>
        <table class="tableau">
          <thead><tr><th>Comité</th><th>Niveau</th><th>Fréquence</th><th>Documents obligatoires</th><th class="num">Délai</th><th></th></tr></thead>
          <tbody>
          @for (t of typesComites(); track t.id) {
            <tr [class.discret]="!t.actif"><td><strong>{{ t.libelle }}</strong><br><small class="discret">{{ t.code }}</small></td><td>{{ t.niveau }}</td><td>{{ freq(t.frequenceMois) }}</td>
              <td class="petit">@for (d of t.documentsObligatoires; track d) { {{ d | libelle }}@if (!$last) {, } }</td><td class="num">{{ t.delaiCrJours }} j</td>
              <td><button class="btn petit lien" (click)="editerType(t)">Modifier</button></td></tr>
          }
          </tbody>
        </table>
        @if (typeEdit(); as e) {
          <div class="carte surface" style="margin-top:20px">
            <h4>{{ e.id ? 'Modifier « ' + e.libelle + ' »' : 'Nouveau type de comité' }}</h4>
            <div class="grille-form">
              @if (!e.id) { <div class="champ"><label>Code</label><input [(ngModel)]="e.code" placeholder="ex. SECTORIEL"></div> }
              <div class="champ"><label>Libellé</label><input [(ngModel)]="e.libelle"></div>
              <div class="champ"><label>Niveau de l'arbre</label><select [(ngModel)]="e.niveauRang">@for (n of niveaux(); track n.id) { <option [ngValue]="n.rang">{{ n.libelle }}</option> }</select></div>
              <div class="champ"><label>Fréquence</label><select [(ngModel)]="e.frequenceMois">@for (f of [1, 2, 3, 4, 6, 12]; track f) { <option [ngValue]="f">{{ freq(f) }}</option> }</select></div>
              <div class="champ"><label>Délai de dépôt des documents (jours, 0 = sans délai)</label><input type="number" min="0" [(ngModel)]="e.delaiCrJours"></div>
              <div class="champ"><label>&nbsp;</label><label style="font-weight:400"><input type="checkbox" [(ngModel)]="e.actif"> actif</label></div>
            </div>
            <label>Documents obligatoires</label>
            <div class="docs">@for (d of documentsCatalogue(); track d[0]) { <label style="font-weight:400"><input type="checkbox" [(ngModel)]="e.documents[d[0]]"> {{ d[1] }}</label> }</div>
            <div class="actions" style="margin-top:12px">
              <button class="btn" (click)="enregistrerType()">Enregistrer</button>
              <button class="btn lien" (click)="typeEdit.set(null)">Annuler</button>
            </div>
          </div>
        } @else {
          <button class="btn secondaire" style="margin-top:20px" (click)="nouveauType()">+ Nouveau type de comité</button>
        }
        <p class="aide">Le seuil d'alerte de régularité et la règle de déblocage des paiements par les livrables se règlent dans « Règles de calcul ».</p>
      }
      @case ('periodes') {
        <div class="carte surface" style="margin-bottom:20px">
          <div class="actions">
            <div><label>Année</label><input type="number" [(ngModel)]="gen.annee" style="width:110px"></div>
            <div><label>Périodicité</label><select [(ngModel)]="gen.periodicite" style="width:160px"><option value="MOIS">Mensuelle</option><option value="TRIMESTRE">Trimestrielle</option><option value="SEMESTRE">Semestrielle</option></select></div>
            <div><label>Jours de saisie après la fin</label><input type="number" [(ngModel)]="gen.joursLimite" style="width:110px"></div>
            <div><label>&nbsp;</label><button class="btn" (click)="generer()">Générer les périodes</button></div>
          </div>
        </div>
        <table class="tableau">
          <thead><tr><th>Période</th><th>Du</th><th>Au</th><th>Limite de saisie</th><th>Statut</th><th></th></tr></thead>
          <tbody>
          @for (p of periodes(); track p.id) {
            <tr>
              <td><strong>{{ p.libelle }}</strong></td><td>{{ p.debut | date:'d MMM y' }}</td><td>{{ p.fin | date:'d MMM y' }}</td><td>{{ p.limiteSaisie | date:'d MMM y' }}</td>
              <td><span class="pastille" [class]="p.statut === 'OUVERTE' ? 'ACTIF' : p.statut === 'CLOTUREE' ? 'FIGEE' : ''">{{ p.statut | libelle }}</span></td>
              <td class="nowrap">
                @if (p.statut !== 'OUVERTE') { <button class="btn petit lien" (click)="statut(p, 'OUVERTE')">Ouvrir</button> }
                @if (p.statut === 'OUVERTE') { <button class="btn petit lien" (click)="statut(p, 'EN_VALIDATION')">Fermer la saisie</button> }
                @if (p.statut !== 'CLOTUREE') { · <button class="btn petit lien" (click)="statut(p, 'CLOTUREE')">Clôturer (figer)</button> }
                · <button class="btn petit lien" (click)="recalculer(p)">Recalculer</button>
              </td>
            </tr>
          }
          </tbody>
        </table>
        <p class="aide">Clôturer une période fige ses déclarations validées : elles ne peuvent plus être modifiées, seulement contestées par une nouvelle version tracée.</p>
      }
      @case ('incompatibilites') {
        <p class="discret">Séparation des tâches : deux rôles incompatibles ne peuvent pas être tenus par la même personne, sur le même nœud ou partout. C'est ce qui garantit l'indépendance des agents physique et financier.</p>
        <table class="tableau">
          <thead><tr><th>Rôle A</th><th>Rôle B</th><th>Portée</th><th>Motif</th><th></th></tr></thead>
          <tbody>
          @for (i of incompatibilites(); track i.id) {
            <tr><td>{{ libelleRole(i.roleA) }}</td><td>{{ libelleRole(i.roleB) }}</td><td>{{ i.portee | libelle }}</td><td class="petit">{{ i.motif }}</td>
              <td><button class="btn petit lien" (click)="retirerIncompatibilite(i)">Retirer</button></td></tr>
          }
          </tbody>
        </table>
        <div class="carte surface" style="margin-top:20px">
          <div class="grille-form">
            <div class="champ"><label>Rôle A</label><select [(ngModel)]="inc.roleA">@for (r of roles(); track r.code) { <option [value]="r.code">{{ r.libelle }}</option> }</select></div>
            <div class="champ"><label>Rôle B</label><select [(ngModel)]="inc.roleB">@for (r of roles(); track r.code) { <option [value]="r.code">{{ r.libelle }}</option> }</select></div>
            <div class="champ"><label>Portée</label><select [(ngModel)]="inc.portee"><option value="MEME_NOEUD">Sur le même nœud</option><option value="GLOBAL">Partout</option></select></div>
            <div class="champ"><label>Motif</label><input [(ngModel)]="inc.motif"></div>
          </div>
          <button class="btn" [disabled]="!inc.roleA || !inc.roleB" (click)="ajouterIncompatibilite()">Ajouter</button>
        </div>
      }
    }
  </div>`,
  styles: [`
    .param { display: grid; grid-template-columns: minmax(0, 3fr) minmax(220px, 2fr); gap: 24px; border-bottom: 1px solid var(--filet); padding: 16px 0; }
    .param h4 { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; margin-bottom: 4px; }
    .valeur { font-family: var(--titre); font-size: 18px; margin-bottom: 4px; }
    .seuils { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
    .erreur-txt { color: var(--critique); }
    .docs { display: flex; flex-wrap: wrap; gap: 6px 18px; margin-top: 6px; }
    @media (max-width: 760px) { .param { grid-template-columns: 1fr; } }
  `]
})
export class AdminParametrageComponent {
  private api = inject(ApiService);
  private session = inject(SessionService);
  onglet = signal<Onglet>('parametres');
  erreur = signal<string | null>(null);
  info = signal<string | null>(null);
  parametres = signal<ParametreVue[]>([]);
  niveaux = signal<NiveauVue[]>([]);
  modeles = signal<ModeleVue[]>([]);
  periodes = signal<Periode[]>([]);
  incompatibilites = signal<Incompatibilite[]>([]);
  roles = signal<RoleRef[]>([]);
  edition = signal<Edition | null>(null);
  nouveauNiveau = { code: '', libelle: '', libellePluriel: '' };
  gen = { annee: new Date().getFullYear() + 1, periodicite: 'TRIMESTRE', joursLimite: 15 };
  inc = { roleA: '', roleB: '', portee: 'MEME_NOEUD', motif: '' };
  typesComites = signal<TypeComiteVue[]>([]);
  documentsCatalogue = signal<[string, string][]>([]);
  typeEdit = signal<TypeEdit | null>(null);
  freq = frequence;

  constructor() { this.tout(); this.api.roles().subscribe(r => this.roles.set(r)); }

  private ko = (e: unknown) => { this.info.set(null); this.erreur.set(messageErreur(e)); };
  private ok(m: string) { this.erreur.set(null); this.info.set(m); }

  tout() {
    this.api.parametres().subscribe({ next: p => this.parametres.set(p), error: this.ko });
    this.api.niveaux().subscribe({ next: n => this.niveaux.set(n), error: this.ko });
    this.api.modeles().subscribe({ next: m => this.modeles.set(m), error: this.ko });
    this.api.periodesAdmin().subscribe({ next: p => this.periodes.set(p), error: this.ko });
    this.api.incompatibilites().subscribe({ next: i => this.incompatibilites.set(i), error: this.ko });
    this.api.typesComites().subscribe({ next: t => this.typesComites.set(t), error: this.ko });
    this.api.referentielGouvernance().subscribe({ next: r => this.documentsCatalogue.set(Object.entries(r.documents)), error: this.ko });
  }

  editerType(t: TypeComiteVue) {
    this.typeEdit.set({ id: t.id, code: t.code, libelle: t.libelle, niveauRang: t.niveauRang, frequenceMois: t.frequenceMois,
      documents: Object.fromEntries(t.documentsObligatoires.map(d => [d, true])), delaiCrJours: t.delaiCrJours, actif: t.actif });
  }
  nouveauType() { this.typeEdit.set({ id: null, code: '', libelle: '', niveauRang: 1, frequenceMois: 3, documents: { COMPTE_RENDU: true }, delaiCrJours: 15, actif: true }); }
  enregistrerType() {
    const e = this.typeEdit(); if (!e) return;
    const f = { code: e.code, libelle: e.libelle, niveauRang: Number(e.niveauRang), frequenceMois: Number(e.frequenceMois), delaiCrJours: Number(e.delaiCrJours),
      actif: e.actif, documentsObligatoires: Object.entries(e.documents).filter(([, v]) => v).map(([k]) => k) };
    const req = e.id ? this.api.modifierTypeComite(e.id, f) : this.api.creerTypeComite(f);
    req.subscribe({ next: () => { this.typeEdit.set(null); this.ok('Type de comité enregistré. Il s\'applique aux nouveaux comités ; les comités existants gardent leurs réglages.'); this.tout(); }, error: this.ko });
  }

  choix(o: string) { return CHOIX[o] ?? o; }
  options(p: ParametreVue) { return (p.options ?? '').split(',').filter(Boolean); }
  private lire(v: string) { try { return JSON.parse(v); } catch { return v; } }
  afficheBrut(v: string, type: string): string {
    const x = this.lire(v);
    const n = (v: number) => new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2 }).format(v);
    if (type === 'SEUILS') return `vigilance ${n(x.vigilance)} · aligné ${n(x.aligne)} · haut ${n(x.haut)}`;
    if (type === 'BOOLEEN') return x ? 'Oui' : 'Non';
    if (typeof x === 'number') return new Intl.NumberFormat('fr-FR').format(x);
    return CHOIX[String(x)] ?? String(x);
  }
  affiche(p: ParametreVue) { return this.afficheBrut(p.valeur, p.type); }
  editer(p: ParametreVue) { const v = this.lire(p.valeur); this.edition.set({ p, valeur: typeof v === 'object' ? { ...v } : v }); }
  enregistrerParametre() {
    const e = this.edition(); if (!e) return;
    let v = e.valeur;
    if (e.p.type === 'SEUILS') v = { haut: Number(v.haut), aligne: Number(v.aligne), vigilance: Number(v.vigilance) };
    if (['NOMBRE', 'ENTIER'].includes(e.p.type)) v = Number(v);
    this.api.modifierParametre(e.p.cle, JSON.stringify(v)).subscribe({
      next: p => { this.parametres.set(p); this.edition.set(null); this.ok('Paramètre enregistré. Les indicateurs sont recalculés si nécessaire.'); this.session.charger(); },
      error: this.ko
    });
  }

  renommerNiveau(n: NiveauVue) {
    this.api.renommerNiveau(n.id, { code: n.code, libelle: n.libelle, libellePluriel: n.libellePluriel }).subscribe({ next: () => { this.ok('Niveau enregistré.'); this.session.charger(); }, error: this.ko });
  }
  ajouterNiveau() {
    this.api.ajouterNiveau(this.nouveauNiveau).subscribe({ next: () => { this.ok('Niveau ajouté.'); this.nouveauNiveau = { code: '', libelle: '', libellePluriel: '' }; this.tout(); }, error: this.ko });
  }
  supprimerNiveau(n: NiveauVue) { this.api.supprimerNiveau(n.id).subscribe({ next: () => { this.ok('Niveau supprimé.'); this.tout(); }, error: this.ko }); }

  total(m: ModeleVue) { return Math.round(m.phases.reduce((s, p) => s + Number(p.poids || 0), 0) * 100) / 100; }
  enregistrerModele(m: ModeleVue) {
    const f = { code: m.code, libelle: m.libelle, actif: m.actif, phases: m.phases.map(p => ({ code: p.code, etape: p.etape, libelle: p.libelle, poids: Number(p.poids) })) };
    const req = m.id ? this.api.modifierModele(m.id, f) : this.api.creerModele(f);
    req.subscribe({ next: () => { this.ok('Modèle enregistré.'); this.tout(); }, error: this.ko });
  }
  nouveauModele() {
    const libelle = 'Nouveau modèle';
    this.modeles.update(l => [...l, { id: '', code: 'MODELE_' + (l.length + 1), libelle, actif: true, phases: [
      { etape: 'PREPARATION', code: 'P1', libelle: 'Études', poids: 10 }, { etape: 'PREPARATION', code: 'P2', libelle: 'Planification', poids: 5 },
      { etape: 'REALISATION', code: 'P3', libelle: 'Réalisation (build)', poids: 65 }, { etape: 'REALISATION', code: 'P4', libelle: 'Exploitation (run)', poids: 20 }] }]);
  }

  generer() { this.api.genererPeriodes(this.gen).subscribe({ next: p => { this.periodes.set(p); this.ok('Périodes générées.'); this.session.charger(); }, error: this.ko }); }
  statut(p: Periode, s: string) {
    this.api.statutPeriode(p.id, s).subscribe({ next: () => { this.ok('Période ' + p.libelle + ' : ' + s.toLowerCase().replace('_', ' ') + '.'); this.tout(); this.session.charger(); }, error: this.ko });
  }
  recalculer(p: Periode) { this.api.recalculer(p.id).subscribe({ next: r => this.ok(r.noeudsRecalcules + ' nœuds recalculés pour ' + p.libelle + '.'), error: this.ko }); }

  libelleRole(c: string) { return this.roles().find(r => r.code === c)?.libelle ?? c; }
  ajouterIncompatibilite() { this.api.ajouterIncompatibilite(this.inc).subscribe({ next: () => { this.ok('Incompatibilité ajoutée.'); this.tout(); }, error: this.ko }); }
  retirerIncompatibilite(i: Incompatibilite) { this.api.retirerIncompatibilite(i.id).subscribe({ next: () => { this.ok('Incompatibilité retirée.'); this.tout(); }, error: this.ko }); }
}
