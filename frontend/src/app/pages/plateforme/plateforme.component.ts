import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { JournalAudit, Organisation } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';

/** Console de l'opérateur de la plateforme : organisations clientes (un realm Keycloak chacune), isolement, quotas. */
@Component({
  selector: 'seap-plateforme',
  standalone: true,
  imports: [FormsModule, LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">00</span>Plateforme</div>
        <h1>Organisations clientes</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Chaque organisation reçoit son realm Keycloak, ses niveaux, ses modèles de phasage, ses périodes et un premier administrateur des accès.</div>
      </div>
      <button class="btn" (click)="ouvrirCreation()">+ Nouvelle organisation</button>
    </div>
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
    @if (info()) { <div class="message succes">{{ info() }}</div> }
    @if (sante(); as s) {
      <div class="grille-kpi">
        <div class="kpi accent"><div class="libelle">Organisations</div><div class="valeur">{{ s['organisations'] }}</div></div>
        <div class="kpi"><div class="libelle">Mémoire</div><div class="valeur">{{ s['memoireUtiliseeMo'] }}<small style="font-size:16px"> Mo</small></div><div class="detail">sur {{ s['memoireMaxMo'] }} Mo · {{ s['processeurs'] }} processeurs</div></div>
        <div class="kpi"><div class="libelle">Keycloak</div><div class="valeur" style="font-size:24px">{{ s['provisionnementKeycloak'] ? 'Provisionnement actif' : 'Simulé' }}</div></div>
      </div>
    }
    <div class="defilement"><table class="tableau">
      <thead><tr><th>Organisation</th><th>Type</th><th>Isolement</th><th>Realm</th><th class="num">Comptes</th><th class="num">Nœuds</th><th>Statut</th><th></th></tr></thead>
      <tbody>
      @for (o of organisations(); track o.id) {
        <tr>
          <td><strong>{{ o.nom }}</strong><br><small class="discret">{{ o.code }} · {{ o.devise }} · créée le {{ o.creeLe | date:'d MMM y' }}</small></td>
          <td>{{ o.type | libelle }}</td>
          <td><select [ngModel]="o.modeIsolement" (ngModelChange)="modifier(o, { modeIsolement: $event })" style="width:auto">
            <option value="MUTUALISE">Mutualisé</option><option value="BASE_DEDIEE">Base dédiée</option><option value="INSTANCE_DEDIEE">Instance dédiée</option></select></td>
          <td class="mono petit">{{ o.realm }}</td>
          <td class="num">{{ o.nbUtilisateurs }} / {{ o.quotaUtilisateurs }}</td><td class="num">{{ o.nbNoeuds }}</td>
          <td><span class="pastille" [class]="o.statut">{{ o.statut | libelle }}</span></td>
          <td>@if (o.statut === 'ACTIF') { <button class="btn lien petit" (click)="modifier(o, { statut: 'SUSPENDU' })">Suspendre</button> }
              @else { <button class="btn lien petit" (click)="modifier(o, { statut: 'ACTIF' })">Réactiver</button> }</td>
        </tr>
      }
      </tbody>
    </table></div>
    <p class="aide">« Base dédiée » et « Instance dédiée » sont enregistrés pour l'exploitation ; le socle actuel sert toutes les organisations depuis la base mutualisée, isolées par identifiant d'organisation.</p>

    <div class="section" style="margin-top:28px">
      <h3>Journal de la plateforme</h3>
      <table class="tableau petit">
        @for (j of journal(); track j.id) { <tr><td class="nowrap">{{ j.horodatage | date:'d MMM y HH:mm' }}</td><td>{{ j.acteur }}</td><td><strong>{{ j.action }}</strong></td><td>{{ j.details }}</td></tr> }
      </table>
    </div>
  </div>

  @if (form(); as f) {
    <div class="voile" (click)="form.set(null)">
      <div class="modale" (click)="$event.stopPropagation()">
        <button class="fermer" (click)="form.set(null)">×</button>
        <h2>Nouvelle organisation</h2>
        <div class="grille-form">
          <div class="champ"><label>Code (realm seap-…)</label><input [(ngModel)]="f.code" placeholder="ex. min-sante"></div>
          <div class="champ"><label>Nom</label><input [(ngModel)]="f.nom"></div>
          <div class="champ"><label>Type</label><select [(ngModel)]="f.type">
            <option value="ADMINISTRATION_PUBLIQUE">Administration publique</option><option value="ENTREPRISE_PUBLIQUE">Entreprise publique</option>
            <option value="ENTREPRISE_PRIVEE">Entreprise privée</option><option value="ONG">ONG / projet</option></select></div>
          <div class="champ"><label>Isolement</label><select [(ngModel)]="f.modeIsolement"><option value="MUTUALISE">Mutualisé</option><option value="BASE_DEDIEE">Base dédiée</option><option value="INSTANCE_DEDIEE">Instance dédiée</option></select></div>
          <div class="champ"><label>Devise</label><input [(ngModel)]="f.devise" maxlength="3"></div>
          <div class="champ"><label>Quota de comptes</label><input type="number" [(ngModel)]="f.quotaUtilisateurs"></div>
        </div>
        <h4 style="margin:6px 0 10px">Premier administrateur des accès</h4>
        <div class="grille-form">
          <div class="champ"><label>Identifiant</label><input [(ngModel)]="f.adminIdentifiant"></div>
          <div class="champ"><label>E-mail</label><input type="email" [(ngModel)]="f.adminEmail"></div>
          <div class="champ"><label>Prénom</label><input [(ngModel)]="f.adminPrenom"></div>
          <div class="champ"><label>Nom</label><input [(ngModel)]="f.adminNom"></div>
        </div>
        <div class="actions"><button class="btn" (click)="creer(f)" [disabled]="!f.code || !f.nom || !f.adminIdentifiant">Créer</button><button class="btn secondaire" (click)="form.set(null)">Annuler</button></div>
      </div>
    </div>
  }
  @if (motDePasse(); as m) {
    <div class="voile"><div class="modale">
      <h2>Organisation créée</h2>
      <p>Mot de passe temporaire de l'administrateur <strong>{{ m.qui }}</strong>, à transmettre par un canal sûr :</p>
      <p class="mono" style="font-size:22px">{{ m.valeur }}</p>
      <button class="btn" (click)="motDePasse.set(null)">J'ai noté le mot de passe</button>
    </div></div>
  }`
})
export class PlateformeComponent {
  private api = inject(ApiService);
  organisations = signal<Organisation[]>([]);
  journal = signal<JournalAudit[]>([]);
  sante = signal<Record<string, unknown> | null>(null);
  erreur = signal<string | null>(null);
  info = signal<string | null>(null);
  form = signal<any>(null);
  motDePasse = signal<{ qui: string; valeur: string } | null>(null);

  constructor() { this.charger(); }
  private ko = (e: unknown) => { this.info.set(null); this.erreur.set(messageErreur(e)); };

  charger() {
    this.api.organisations().subscribe({ next: o => this.organisations.set(o), error: this.ko });
    this.api.santePlateforme().subscribe({ next: s => this.sante.set(s), error: this.ko });
    this.api.journalPlateforme().subscribe({ next: j => this.journal.set(j), error: this.ko });
  }
  ouvrirCreation() {
    this.form.set({ code: '', nom: '', type: 'ADMINISTRATION_PUBLIQUE', modeIsolement: 'MUTUALISE', devise: 'XOF', quotaUtilisateurs: 500,
      adminIdentifiant: 'admin.acces', adminEmail: '', adminPrenom: '', adminNom: '' });
  }
  creer(f: any) {
    this.api.creerOrganisation({ ...f, adminEmail: f.adminEmail || null }).subscribe({
      next: r => { this.form.set(null); this.info.set('Organisation ' + r.organisation.nom + ' créée (realm ' + r.organisation.realm + ').'); this.charger();
        if (r.motDePasseTemporaire) this.motDePasse.set({ qui: f.adminIdentifiant, valeur: r.motDePasseTemporaire }); },
      error: this.ko
    });
  }
  modifier(o: Organisation, f: object) {
    this.api.modifierOrganisation(o.id, f).subscribe({ next: () => { this.info.set('Organisation ' + o.nom + ' mise à jour.'); this.charger(); }, error: this.ko });
  }
}
