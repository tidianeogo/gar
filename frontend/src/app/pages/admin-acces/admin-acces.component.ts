import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { AffectationVue, NoeudRef, RoleRef, UniteVue, UtilisateurVue } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';

type Onglet = 'utilisateurs' | 'affectations' | 'unites' | 'synthese';

/** Module d'administration des accès : comptes, unités organisationnelles, affectations de rôles. Séparé du paramétrage fonctionnel. */
@Component({
  selector: 'seap-admin-acces',
  standalone: true,
  imports: [FormsModule, LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">A1</span>Administration des accès</div>
        <h1>Comptes et habilitations</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Les comptes sont créés dans Keycloak (realm de l'organisation). Les droits métier sont donnés par affectation d'un rôle sur un nœud, hérités par ses descendants.</div>
      </div>
    </div>
    <div class="onglets">
      <button [class.actif]="onglet() === 'utilisateurs'" (click)="onglet.set('utilisateurs')">Utilisateurs</button>
      <button [class.actif]="onglet() === 'affectations'" (click)="onglet.set('affectations')">Affectations</button>
      <button [class.actif]="onglet() === 'unites'" (click)="onglet.set('unites')">Unités organisationnelles</button>
      <button [class.actif]="onglet() === 'synthese'" (click)="onglet.set('synthese'); chargerSynthese()">Contrôle</button>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (info()) { <div class="message succes">{{ info() }}</div> }

    @switch (onglet()) {
      @case ('utilisateurs') {
        <div class="actions" style="margin-bottom:16px"><button class="btn" (click)="nouvelUtilisateur()">+ Nouveau compte</button>
          <input placeholder="Rechercher…" [(ngModel)]="filtre" style="max-width:280px"></div>
        <div class="defilement"><table class="tableau">
          <thead><tr><th>Utilisateur</th><th>Unité</th><th>Supérieur</th><th>Modules d'administration</th><th class="num">Affect.</th><th>Statut</th><th>Dernière connexion</th><th></th></tr></thead>
          <tbody>
          @for (u of utilisateursFiltres(); track u.id) {
            <tr>
              <td><strong>{{ u.nomComplet }}</strong><br><small class="discret">{{ u.identifiant }}@if (u.fonction) { · {{ u.fonction }} }</small></td>
              <td>{{ u.unite ?? '–' }}</td><td>{{ u.superieur ?? '–' }}</td>
              <td>@for (m of u.modules; track m) { <span class="pastille" style="margin:1px">{{ m | libelle }}</span> }</td>
              <td class="num">{{ u.nbAffectations }}</td>
              <td><span class="pastille" [class]="u.statut">{{ u.statut | libelle }}</span></td>
              <td class="petit">{{ u.derniereConnexion ? (u.derniereConnexion | date:'d MMM y HH:mm') : 'jamais' }}</td>
              <td class="nowrap">
                <button class="btn lien petit" (click)="editerUtilisateur(u)">Modifier</button> ·
                <button class="btn lien petit" (click)="reinitialiser(u)">Mot de passe</button> ·
                <button class="btn lien petit" (click)="voirAffectations(u)">Rôles</button>
              </td>
            </tr>
          }
          </tbody>
        </table></div>
      }
      @case ('affectations') {
        <div class="carte surface" style="margin-bottom:20px">
          <h3 style="margin-bottom:12px">Affecter un rôle</h3>
          <div class="grille-form">
            <div class="champ"><label>Utilisateur</label><select [(ngModel)]="aff.utilisateurId"><option value="">—</option>@for (u of utilisateurs(); track u.id) { <option [value]="u.id">{{ u.nomComplet }}</option> }</select></div>
            <div class="champ"><label>Rôle</label><select [(ngModel)]="aff.role"><option value="">—</option>@for (r of roles(); track r.code) { <option [value]="r.code">{{ r.libelle }}</option> }</select></div>
            <div class="champ"><label>Nœud</label><select [(ngModel)]="aff.noeudId"><option value="">Toute l'organisation</option>@for (n of noeuds(); track n.id) { <option [value]="n.id">{{ indent(n.profondeur) }}{{ n.code }} · {{ n.libelle }}</option> }</select></div>
            <div class="champ"><label>Début</label><input type="date" [(ngModel)]="aff.debut"></div>
            <div class="champ"><label>Fin (facultatif)</label><input type="date" [(ngModel)]="aff.fin"></div>
            <div class="champ"><label>&nbsp;</label><label style="font-weight:400"><input type="checkbox" [(ngModel)]="aff.inclutDescendants"> Inclut les descendants</label></div>
          </div>
          @if (roleChoisi(); as r) { <div class="aide" style="margin-bottom:10px">Permissions : {{ r.permissions.join(', ') }}</div> }
          <button class="btn" [disabled]="!aff.utilisateurId || !aff.role" (click)="affecter()">Affecter</button>
          <div class="aide">Les incompatibilités configurées (par exemple agent physique et agent financier sur un même nœud) sont contrôlées à l'affectation.</div>
        </div>
        <div class="actions" style="margin-bottom:12px"><label style="margin:0">Filtrer par utilisateur</label>
          <select [(ngModel)]="filtreAffUtilisateur" (ngModelChange)="chargerAffectations()" style="max-width:300px"><option value="">Tous</option>@for (u of utilisateurs(); track u.id) { <option [value]="u.id">{{ u.nomComplet }}</option> }</select></div>
        <div class="defilement"><table class="tableau">
          <thead><tr><th>Utilisateur</th><th>Rôle</th><th>Nœud</th><th>Période</th><th>État</th><th></th></tr></thead>
          <tbody>
          @for (a of affectations(); track a.id) {
            <tr>
              <td>{{ a.utilisateur }}</td><td>{{ a.roleLibelle }}</td>
              <td>{{ a.noeud }}@if (a.niveau) { <small class="discret"> · {{ a.niveau }}</small> }@if (!a.inclutDescendants) { <small class="discret"> · nœud seul</small> }</td>
              <td class="petit">{{ a.debut | date:'d MMM y' }} → {{ a.fin ? (a.fin | date:'d MMM y') : '…' }}</td>
              <td><span class="pastille" [class]="a.active ? 'ACTIF' : 'DESACTIVE'">{{ a.active ? 'Active' : 'Inactive' }}</span></td>
              <td><button class="btn lien petit" (click)="retirer(a)">Retirer</button></td>
            </tr>
          } @empty { <tr><td colspan="6" class="vide">Aucune affectation.</td></tr> }
          </tbody>
        </table></div>
      }
      @case ('unites') {
        <div class="grille-2">
          <div><table class="tableau">
            <thead><tr><th>Unité</th><th class="num">Comptes</th><th></th></tr></thead>
            <tbody>
            @for (u of unites(); track u.id) {
              <tr><td [style.padding-left.px]="12 + u.profondeur * 20"><strong>{{ u.code }}</strong> {{ u.libelle }}</td><td class="num">{{ u.nbUtilisateurs }}</td>
                <td class="nowrap"><button class="btn lien petit" (click)="editerUnite(u)">Modifier</button> · <button class="btn lien petit" (click)="supprimerUnite(u)">Supprimer</button></td></tr>
            }
            </tbody>
          </table></div>
          <div class="carte surface">
            <h3 style="margin-bottom:12px">{{ unite.id ? 'Modifier l\\'unité' : 'Nouvelle unité' }}</h3>
            <div class="champ"><label>Unité parente</label><select [(ngModel)]="unite.parentId"><option value="">— racine —</option>@for (u of unites(); track u.id) { <option [value]="u.id">{{ indent(u.profondeur) }}{{ u.libelle }}</option> }</select></div>
            <div class="champ"><label>Code</label><input [(ngModel)]="unite.code"></div>
            <div class="champ"><label>Libellé</label><input [(ngModel)]="unite.libelle"></div>
            <div class="actions"><button class="btn" (click)="enregistrerUnite()" [disabled]="!unite.code || !unite.libelle">Enregistrer</button>
              @if (unite.id) { <button class="btn lien" (click)="unite = { id: null, parentId: '', code: '', libelle: '' }">Annuler</button> }</div>
          </div>
        </div>
      }
      @case ('synthese') {
        @if (synthese(); as s) {
          <div class="grille-kpi">
            <div class="kpi accent"><div class="libelle">Comptes actifs</div><div class="valeur">{{ s['comptesActifs'] }}</div><div class="detail">{{ s['comptesEnAttente'] }} en attente · {{ s['comptesDesactives'] }} désactivés</div></div>
            <div class="kpi"><div class="libelle">Affectations</div><div class="valeur">{{ s['affectations'] }}</div></div>
            <div class="kpi"><div class="libelle">Éléments de saisie</div><div class="valeur">{{ s['noeudsSaisie'] }}</div></div>
          </div>
          <div class="grille-2-egal">
            <div class="section"><h3>Sans agent physique</h3>@for (x of liste(s['sansAgentPhysique']); track x) { <div class="petit">{{ x }}</div> } @empty { <div class="message succes">Tous couverts.</div> }</div>
            <div class="section"><h3>Sans agent financier</h3>@for (x of liste(s['sansAgentFinancier']); track x) { <div class="petit">{{ x }}</div> } @empty { <div class="message succes">Tous couverts.</div> }</div>
          </div>
        }
      }
    }
  </div>

  @if (form(); as f) {
    <div class="voile" (click)="form.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <button class="fermer" (click)="form.set(null)">×</button>
        <h2>{{ f.id ? 'Modifier le compte' : 'Nouveau compte' }}</h2>
        <div class="grille-form">
          <div class="champ"><label>Identifiant</label><input [(ngModel)]="f.identifiant" [disabled]="!!f.id"></div>
          <div class="champ"><label>E-mail</label><input type="email" [(ngModel)]="f.email"></div>
          <div class="champ"><label>Prénom</label><input [(ngModel)]="f.prenom"></div>
          <div class="champ"><label>Nom</label><input [(ngModel)]="f.nom"></div>
          <div class="champ"><label>Fonction</label><input [(ngModel)]="f.fonction"></div>
          <div class="champ"><label>Unité</label><select [(ngModel)]="f.uniteOrgId"><option value="">—</option>@for (u of unites(); track u.id) { <option [value]="u.id">{{ indent(u.profondeur) }}{{ u.libelle }}</option> }</select></div>
          <div class="champ"><label>Supérieur hiérarchique</label><select [(ngModel)]="f.superieurId"><option value="">—</option>@for (u of utilisateurs(); track u.id) { @if (u.id !== f.id) { <option [value]="u.id">{{ u.nomComplet }}</option> } }</select></div>
          <div class="champ"><label>Statut</label><select [(ngModel)]="f.statut"><option value="ACTIF">Actif</option><option value="DESACTIVE">Désactivé</option></select></div>
        </div>
        <div class="champ"><label>Modules d'administration</label>
          @for (m of modulesDispo; track m) { <label style="font-weight:400"><input type="checkbox" [checked]="f.modules.includes(m)" (change)="basculer(f.modules, m)"> {{ m | libelle }}</label> }
          <div class="aide">Les droits métier (saisie, validation, lecture) se donnent par affectation, pas ici.</div>
        </div>
        <div class="actions"><button class="btn" (click)="enregistrerUtilisateur(f)" [disabled]="!f.identifiant">Enregistrer</button><button class="btn secondaire" (click)="form.set(null)">Annuler</button></div>
      </div>
    </div>
  }
  @if (motDePasse(); as m) {
    <div class="voile" (click)="motDePasse.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <h2>Mot de passe temporaire</h2>
        <p>Communiquez-le à <strong>{{ m.qui }}</strong> par un canal sûr. Il devra le changer à la première connexion.</p>
        <p class="mono" style="font-size:22px; letter-spacing:.05em">{{ m.valeur }}</p>
        <button class="btn" (click)="motDePasse.set(null)">J'ai noté le mot de passe</button>
      </div>
    </div>
  }`
})
export class AdminAccesComponent {
  private api = inject(ApiService);
  onglet = signal<Onglet>('utilisateurs');
  erreur = signal<string | null>(null);
  info = signal<string | null>(null);
  utilisateurs = signal<UtilisateurVue[]>([]);
  unites = signal<UniteVue[]>([]);
  affectations = signal<AffectationVue[]>([]);
  roles = signal<RoleRef[]>([]);
  noeuds = signal<NoeudRef[]>([]);
  synthese = signal<Record<string, unknown> | null>(null);
  form = signal<any>(null);
  motDePasse = signal<{ qui: string; valeur: string } | null>(null);
  modulesDispo = ['ADMIN_ACCES', 'ADMIN_FONCTIONNEL', 'AUDITEUR'];
  filtre = '';
  filtreAffUtilisateur = '';
  aff = { utilisateurId: '', role: '', noeudId: '', inclutDescendants: true, debut: new Date().toISOString().slice(0, 10), fin: '' };
  unite: { id: string | null; parentId: string; code: string; libelle: string } = { id: null, parentId: '', code: '', libelle: '' };

  constructor() {
    this.chargerUtilisateurs(); this.chargerUnites(); this.chargerAffectations();
    this.api.roles().subscribe(r => this.roles.set(r));
    this.api.noeudsRef().subscribe(n => this.noeuds.set(n));
  }

  private ko = (e: unknown) => { this.info.set(null); this.erreur.set(messageErreur(e)); };
  private ok(m: string) { this.erreur.set(null); this.info.set(m); }
  indent(p: number) { return '  '.repeat(p); }
  liste(v: unknown): string[] { return (v as string[]) ?? []; }
  roleChoisi() { return this.roles().find(r => r.code === this.aff.role); }
  basculer(l: string[], m: string) { const i = l.indexOf(m); i >= 0 ? l.splice(i, 1) : l.push(m); }

  chargerUtilisateurs() { this.api.utilisateurs().subscribe({ next: u => this.utilisateurs.set(u), error: this.ko }); }
  chargerUnites() { this.api.unites().subscribe({ next: u => this.unites.set(u), error: this.ko }); }
  chargerAffectations() { this.api.affectations(this.filtreAffUtilisateur || null).subscribe({ next: a => this.affectations.set(a), error: this.ko }); }
  chargerSynthese() { this.api.syntheseAcces().subscribe({ next: s => this.synthese.set(s), error: this.ko }); }

  utilisateursFiltres() {
    const f = this.filtre.toLowerCase();
    return this.utilisateurs().filter(u => !f || (u.nomComplet + ' ' + u.identifiant + ' ' + (u.unite ?? '')).toLowerCase().includes(f));
  }

  nouvelUtilisateur() { this.form.set({ id: null, identifiant: '', email: '', prenom: '', nom: '', fonction: '', uniteOrgId: '', superieurId: '', modules: [], statut: 'ACTIF' }); }
  editerUtilisateur(u: UtilisateurVue) {
    this.form.set({ id: u.id, identifiant: u.identifiant, email: u.email ?? '', prenom: u.prenom ?? '', nom: u.nom ?? '', fonction: u.fonction ?? '',
      uniteOrgId: u.uniteOrgId ?? '', superieurId: u.superieurId ?? '', modules: [...u.modules], statut: u.statut });
  }
  enregistrerUtilisateur(f: any) {
    const corps = { ...f, uniteOrgId: f.uniteOrgId || null, superieurId: f.superieurId || null, email: f.email || null };
    delete corps.id;
    if (f.id) {
      this.api.modifierUtilisateur(f.id, corps).subscribe({ next: () => { this.form.set(null); this.ok('Compte modifié.'); this.chargerUtilisateurs(); }, error: this.ko });
    } else {
      this.api.creerUtilisateur(corps).subscribe({
        next: r => { this.form.set(null); this.ok('Compte créé.'); this.chargerUtilisateurs(); if (r.motDePasseTemporaire) this.motDePasse.set({ qui: r.identifiant, valeur: r.motDePasseTemporaire }); },
        error: this.ko
      });
    }
  }
  reinitialiser(u: UtilisateurVue) {
    this.api.reinitialiserMotDePasse(u.id).subscribe({
      next: r => r.motDePasseTemporaire ? this.motDePasse.set({ qui: u.identifiant, valeur: r.motDePasseTemporaire }) : this.ok(r.message ?? 'Mot de passe réinitialisé.'),
      error: this.ko
    });
  }
  voirAffectations(u: UtilisateurVue) { this.filtreAffUtilisateur = u.id; this.aff.utilisateurId = u.id; this.chargerAffectations(); this.onglet.set('affectations'); }

  affecter() {
    const f = { ...this.aff, noeudId: this.aff.noeudId || null, fin: this.aff.fin || null, debut: this.aff.debut || null };
    this.api.affecter(f).subscribe({ next: () => { this.ok('Rôle affecté.'); this.chargerAffectations(); this.chargerUtilisateurs(); }, error: this.ko });
  }
  retirer(a: AffectationVue) {
    this.api.retirerAffectation(a.id).subscribe({ next: () => { this.ok('Affectation retirée.'); this.chargerAffectations(); }, error: this.ko });
  }

  editerUnite(u: UniteVue) { this.unite = { id: u.id, parentId: u.parentId ?? '', code: u.code, libelle: u.libelle }; }
  enregistrerUnite() {
    const f = { parentId: this.unite.parentId || null, code: this.unite.code, libelle: this.unite.libelle };
    const req = this.unite.id ? this.api.modifierUnite(this.unite.id, f) : this.api.creerUnite(f);
    req.subscribe({ next: () => { this.ok('Unité enregistrée.'); this.unite = { id: null, parentId: '', code: '', libelle: '' }; this.chargerUnites(); }, error: this.ko });
  }
  supprimerUnite(u: UniteVue) {
    this.api.supprimerUnite(u.id).subscribe({ next: () => { this.ok('Unité supprimée.'); this.chargerUnites(); }, error: this.ko });
  }
}
