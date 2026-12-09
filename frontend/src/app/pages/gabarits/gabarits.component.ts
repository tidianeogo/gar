import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { GabaritVue, GabaritsVue } from '../../core/modeles';
import { LibellePipe } from '../../shared/format.pipes';

interface SectionEdit {
  numero: string; titre: string; nature: string; obligatoire: boolean; repetition: string;
  profilRedacteur: string | null; tableaux: string; consigne: string | null;
}

/**
 * E-ADM-01 · Gabarits des documents (CIR-10) : la DPB fixe le plan de chaque type de document, versionné.
 * Un gabarit actif n'est plus modifiable : on en crée une nouvelle version, qui s'applique à partir de la campagne indiquée.
 */
@Component({
  selector: 'gar-gabarits',
  standalone: true,
  imports: [FormsModule, LibellePipe, DatePipe],
  template: `
  <div class="page">
    <div class="entete-page">
      <div>
        <div class="surtitre"><span class="num">E-ADM-01</span>Administration</div>
        <h1>Gabarits des documents</h1>
        <div class="barre-degrade"></div>
        <div class="sous-titre">Plan type de chaque document : sections, rédacteur par défaut, tableaux prévus. Les documents déjà ouverts gardent leur gabarit.</div>
      </div>
      @if (vue()?.peutParametrer) {
        <div class="actions">
          @for (t of types; track t) { <button class="btn secondaire" (click)="nouvelle(t)">Nouvelle version {{ t === 'RECUEIL_PAP' ? 'recueil' : t }}</button> }
        </div>
      }
    </div>
    @if (message()) { <div class="message succes">{{ message() }}</div> }
    @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }

    @if (vue(); as v) {
      <div class="cadran section">
        <div class="corps defilement">
          <table class="tableau">
            <thead><tr><th>Gabarit</th><th>Document</th><th class="num">Version</th><th>À partir de</th><th>Statut</th><th class="num">Sections</th><th>Activé le</th></tr></thead>
            <tbody>
              @for (g of v.gabarits; track g.id) {
                <tr class="cliquable" [class.selection]="g.id === choisi()?.id" (click)="choisir(g)">
                  <td><strong>{{ g.code }}</strong></td><td>{{ g.typeDocument | libelle }}</td><td class="num">{{ g.version }}</td>
                  <td>campagne {{ g.campagneDebut }}</td><td><span class="pastille" [class]="g.statut">{{ g.statut | libelle }}</span></td>
                  <td class="num">{{ g.sections.length }}</td><td>{{ g.activeLe ? (g.activeLe | date:'d MMM y') : '—' }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>

      @if (choisi(); as g) {
        <div class="entete-page" style="margin-bottom:12px">
          <h2>{{ g.code }} · {{ g.typeDocument | libelle }}</h2>
          @if (editable()) {
            <div class="actions">
              <label style="display:flex;gap:6px;align-items:center">À partir de la campagne <input type="number" style="width:90px" [(ngModel)]="campagneDebut"></label>
              <button class="btn secondaire" (click)="ajouter()">+ Section</button>
              <button class="btn" (click)="enregistrer(g)">Enregistrer</button>
              <button class="btn ok" (click)="activer(g)">Activer</button>
            </div>
          }
        </div>
        @if (!editable()) { <p class="petit discret">Gabarit {{ g.statut === 'ACTIVE' ? 'actif' : 'retiré' }} : lecture seule. Créez une nouvelle version pour modifier le plan.</p> }
        <div class="defilement">
          <table class="tableau">
            <thead><tr><th>N°</th><th>Titre</th><th>Nature</th><th>Répétition</th><th>Rédacteur par défaut</th><th>Oblig.</th><th>Tableaux prévus</th><th>Consigne</th>@if (editable()) { <th></th> }</tr></thead>
            <tbody>
              @for (s of sections; track $index; let i = $index) {
                @if (editable()) {
                  <tr>
                    <td><input style="width:56px" [(ngModel)]="s.numero"></td>
                    <td><input [(ngModel)]="s.titre"></td>
                    <td><select [(ngModel)]="s.nature">@for (n of natures; track n) { <option [value]="n">{{ n | libelle }}</option> }</select></td>
                    <td><select [(ngModel)]="s.repetition"><option value="AUCUNE">Unique</option><option value="PAR_PROGRAMME">Par programme</option><option value="PAR_ACTION">Par action</option></select></td>
                    <td><select [(ngModel)]="s.profilRedacteur"><option [ngValue]="null">—</option>@for (p of v.profils; track p.code) { <option [ngValue]="p.code">{{ p.libelle }}</option> }</select></td>
                    <td><input type="checkbox" style="width:auto" [(ngModel)]="s.obligatoire"></td>
                    <td><input [(ngModel)]="s.tableaux" placeholder="CMR-01, CRE-T11:ACTION" [disabled]="s.nature === 'TEXTE'"></td>
                    <td><textarea rows="1" [(ngModel)]="s.consigne"></textarea></td>
                    <td class="nowrap">
                      <button class="btn petit lien" [disabled]="i === 0" (click)="deplacer(i, -1)" title="Monter">↑</button>
                      <button class="btn petit lien" [disabled]="i === sections.length - 1" (click)="deplacer(i, 1)" title="Descendre">↓</button>
                      <button class="btn petit lien" (click)="sections.splice(i, 1)" title="Supprimer">×</button>
                    </td>
                  </tr>
                } @else {
                  <tr><td>{{ s.numero }}</td><td>{{ s.titre }}</td><td>{{ s.nature | libelle }}</td><td>{{ s.repetition === 'AUCUNE' ? 'Unique' : (s.repetition | libelle) }}</td>
                    <td>{{ libelleProfil(s.profilRedacteur) }}</td><td>{{ s.obligatoire ? 'oui' : 'non' }}</td><td class="petit">{{ s.tableaux || '—' }}</td><td class="petit discret">{{ s.consigne }}</td></tr>
                }
              }
            </tbody>
          </table>
        </div>
      }

      <div class="section" style="margin-top:28px">
        <h3>Catalogue des tableaux</h3>
        <table class="tableau">
          <thead><tr><th>Code</th><th>Tableau</th><th>Source</th><th>Usage</th><th>Paramètres</th><th>Disponible</th></tr></thead>
          <tbody>@for (c of v.catalogue; track c.code) {
            <tr><td><strong>{{ c.code }}</strong></td><td>{{ c.titre }}</td><td>{{ c.source }}</td><td class="petit">{{ c.usage }}</td><td class="petit">{{ c.parametres }}</td>
              <td>@if (c.disponible) { <span class="pastille VERT">oui</span> } @else { <span class="pastille ORANGE">à venir</span> }</td></tr>
          }</tbody>
        </table>
      </div>
    } @else if (!erreur()) { <div class="vide">Chargement…</div> }
  </div>`
})
export class GabaritsComponent {
  private api = inject(ApiService);
  types = ['PAP', 'DPPD', 'RECUEIL_PAP'];
  natures = ['TEXTE', 'TABLEAU', 'MIXTE'];
  vue = signal<GabaritsVue | null>(null);
  choisiId = signal<string | null>(null);
  choisi = computed(() => this.vue()?.gabarits.find(g => g.id === this.choisiId()) ?? null);
  editable = computed(() => !!this.vue()?.peutParametrer && this.choisi()?.statut === 'BROUILLON');
  erreur = signal<string | null>(null);
  message = signal<string | null>(null);
  sections: SectionEdit[] = [];
  campagneDebut = new Date().getFullYear();

  constructor() { this.charger(); }

  charger(id?: string) {
    this.api.gabarits().subscribe({
      next: v => {
        this.vue.set(v);
        const g = v.gabarits.find(x => x.id === (id ?? this.choisiId())) ?? v.gabarits.find(x => x.statut === 'BROUILLON') ?? v.gabarits[0];
        if (g) this.choisir(g);
      },
      error: e => this.erreur.set(messageErreur(e))
    });
  }

  choisir(g: GabaritVue) {
    this.choisiId.set(g.id);
    this.campagneDebut = g.campagneDebut;
    this.sections = g.sections.map(s => ({ numero: s.numero, titre: s.titre, nature: s.nature, obligatoire: s.obligatoire, repetition: s.repetition,
      profilRedacteur: s.profilRedacteur, tableaux: s.tableaux.join(', '), consigne: s.consigne }));
  }

  libelleProfil(code: string | null) { return this.vue()?.profils.find(p => p.code === code)?.libelle ?? code ?? '—'; }

  ajouter() {
    this.sections.push({ numero: String(this.sections.length + 1), titre: '', nature: 'TEXTE', obligatoire: true, repetition: 'AUCUNE', profilRedacteur: null, tableaux: '', consigne: null });
  }

  deplacer(i: number, d: number) {
    const [s] = this.sections.splice(i, 1);
    this.sections.splice(i + d, 0, s);
  }

  nouvelle(type: string) {
    this.api.nouveauGabarit(type).subscribe({ next: g => { this.ok(`${g.code} créé en brouillon`, g.id); }, error: e => this.erreur.set(messageErreur(e)) });
  }

  enregistrer(g: GabaritVue) {
    const corps = this.sections.map(s => ({ ...s, tableaux: s.nature === 'TEXTE' ? [] : s.tableaux.split(',').map(x => x.trim()).filter(Boolean) }));
    this.api.modifierGabarit(g.id, this.campagneDebut, corps).subscribe({ next: () => this.ok(`${g.code} enregistré`, g.id), error: e => this.erreur.set(messageErreur(e)) });
  }

  activer(g: GabaritVue) {
    if (!confirm(`Activer ${g.code} ? La version active du même type sera retirée ; les documents déjà ouverts gardent leur gabarit.`)) return;
    this.api.activerGabarit(g.id).subscribe({ next: () => this.ok(`${g.code} activé`, g.id), error: e => this.erreur.set(messageErreur(e)) });
  }

  private ok(m: string, id?: string) { this.erreur.set(null); this.message.set(m); this.charger(id); setTimeout(() => this.message.set(null), 4000); }
}
