import { Component, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, messageErreur } from '../../core/api.service';
import { ModeleVue, NoeudVue, UniteVue } from '../../core/modeles';
import { SessionService } from '../../core/session.service';

/** Création d'un nœud (programme, action, activité… selon le paramétrage) sous un parent. */
@Component({
  selector: 'seap-nouveau-noeud',
  standalone: true,
  imports: [FormsModule],
  template: `
  <div class="voile" (click)="ferme.emit()">
    <div class="modale" (click)="$event.stopPropagation()">
      <button class="fermer" (click)="ferme.emit()" aria-label="Fermer">×</button>
      <div class="surtitre">{{ parent ? parent.code + ' · ' + parent.libelle : 'Racine' }}</div>
      <h2>Nouveau {{ niveau()?.libelle?.toLowerCase() ?? 'nœud' }}</h2>
      @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
      <form (ngSubmit)="creer()">
        <div class="champ"><label>Libellé</label><input name="libelle" [(ngModel)]="f.libelle" required></div>
        <div class="grille-form">
          <div class="champ"><label>Code</label><input name="code" [(ngModel)]="f.code" placeholder="automatique"></div>
          <div class="champ"><label>Poids stratégique</label><input name="poids" type="number" min="0" step="any" [(ngModel)]="f.poidsStrategique">
            <div class="aide">Importance relative parmi ses frères, fixée par le niveau supérieur.</div></div>
          <div class="champ"><label>Début prévu</label><input name="debut" type="date" [(ngModel)]="f.debutPrevu"></div>
          <div class="champ"><label>Fin prévue</label><input name="fin" type="date" [(ngModel)]="f.finPrevue"></div>
          <div class="champ"><label>Structure responsable</label>
            <select name="unite" [(ngModel)]="f.uniteOrgId"><option [ngValue]="null">—</option>
              @for (u of unites(); track u.id) { <option [ngValue]="u.id">{{ u.libelle }}</option> }</select></div>
          @if (niveau()?.porteSaisie) {
            <div class="champ"><label>Modèle de phasage</label>
              <select name="modele" [(ngModel)]="f.modelePhasageId" required>
                @for (m of modeles(); track m.id) { <option [ngValue]="m.id">{{ m.libelle }} ({{ poids(m) }})</option> }</select>
              <div class="aide">Les poids des phases restent ajustables avant validation de la planification.</div></div>
          }
        </div>
        <div class="champ"><label>Description</label><textarea name="desc" rows="3" [(ngModel)]="f.description"></textarea></div>
        <div class="actions"><button class="btn" type="submit" [disabled]="!f.libelle || attente()">Créer</button>
          <button class="btn secondaire" type="button" (click)="ferme.emit()">Annuler</button></div>
      </form>
    </div>
  </div>`
})
export class NouveauNoeudComponent implements OnInit {
  @Input() parent: NoeudVue | null = null;
  @Output() ferme = new EventEmitter<void>();
  @Output() cree = new EventEmitter<string>();
  private api = inject(ApiService);
  private session = inject(SessionService);
  modeles = signal<ModeleVue[]>([]);
  unites = signal<UniteVue[]>([]);
  erreur = signal<string | null>(null);
  attente = signal(false);
  f: { libelle: string; code: string; poidsStrategique: number; debutPrevu: string | null; finPrevue: string | null; uniteOrgId: string | null; modelePhasageId: string | null; description: string } =
    { libelle: '', code: '', poidsStrategique: 1, debutPrevu: null, finPrevue: null, uniteOrgId: null, modelePhasageId: null, description: '' };

  niveau() { return this.session.niveau(this.parent ? this.parent.niveauRang + 1 : 1); }
  poids(m: ModeleVue) { return m.phases.map(p => p.poids).join(' / '); }

  ngOnInit() {
    this.api.modelesPortail().subscribe(m => { this.modeles.set(m); if (m.length) this.f.modelePhasageId = m[0].id; });
    this.api.unitesPortail().subscribe(u => this.unites.set(u));
  }

  creer() {
    this.attente.set(true);
    this.api.creerNoeud({ ...this.f, code: this.f.code || null, parentId: this.parent?.id ?? null,
      modelePhasageId: this.niveau()?.porteSaisie ? this.f.modelePhasageId : null }).subscribe({
      next: r => { this.cree.emit(r.id); this.ferme.emit(); },
      error: e => { this.erreur.set(messageErreur(e)); this.attente.set(false); }
    });
  }
}
