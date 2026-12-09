import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { ApiService, messageErreur } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { ConfigService } from '../../core/config.service';
import { LogoComponent } from '../../shared/logo.component';

@Component({
  selector: 'gar-connexion',
  standalone: true,
  imports: [FormsModule, LogoComponent],
  template: `
  <div class="ecran">
    <section class="gauche">
      <gar-logo [clair]="true" />
      <div class="accroche">
        <div class="surtitre clair"><span class="num">01</span>Gestion axée sur les résultats</div>
        <h1>Fixer des cibles.<br>Relier résultats et crédits.<br><span class="degrade">Décider sur des faits.</span></h1>
        <p>Cadre de mesure des résultats des programmes et actions : indicateurs pondérés, cibles du PAP, suivi trimestriel de la réalisation et des décaissements en AE et CP.</p>
      </div>
      <ol class="etapes">
        <li><span>01</span>Efficacité : atteinte des cibles (Teff)</li>
        <li><span>02</span>Efficience : résultats rapportés aux crédits consommés</li>
        <li><span>03</span>Cohérence : rythmes physique et financier</li>
      </ol>
    </section>
    <section class="droite">
      <form (ngSubmit)="continuer()" class="formulaire">
        <h2>Connexion</h2>
        <p class="discret">Indiquez le code de votre organisation. Vous serez dirigé vers sa page d'authentification.</p>
        @if (erreur()) { <div class="message erreur">{{ erreur() }}</div> }
        <div class="champ">
          <label for="code">Code de l'organisation</label>
          <input id="code" name="code" [(ngModel)]="code" autocomplete="organization" required autofocus>
        </div>
        <button class="btn fleche" type="submit" [disabled]="!code || attente()">Continuer </button>
        <div class="separateur"></div>
        <button type="button" class="btn lien" (click)="plateforme()">Console plateforme (opérateur)</button>
      </form>
    </section>
  </div>`,
  styles: [`
    .ecran { display: grid; grid-template-columns: 1.1fr 1fr; min-height: 100vh; }
    .gauche { background: var(--encre); color: #fff; padding: 40px 56px; display: flex; flex-direction: column; justify-content: space-between; gap: 40px; }
    .accroche h1 { font-size: 44px; font-weight: 300; margin: 8px 0 20px; }
    .accroche p { color: rgba(255,255,255,.75); max-width: 520px; font-size: 16px; }
    .degrade { background: var(--degrade); -webkit-background-clip: text; background-clip: text; color: transparent; }
    .surtitre.clair { color: rgba(255,255,255,.6); } .surtitre.clair .num { color: var(--cyan); }
    .surtitre.clair::after { background: rgba(255,255,255,.3); }
    .etapes { list-style: none; padding: 0; margin: 0; display: grid; gap: 10px; color: rgba(255,255,255,.85); }
    .etapes span { font-family: var(--titre); color: var(--cyan); margin-right: 12px; }
    .droite { display: flex; align-items: center; justify-content: center; padding: 40px 24px; }
    .formulaire { width: 100%; max-width: 380px; }
    .formulaire h2 { font-size: 30px; font-weight: 300; margin-bottom: 8px; }
    .separateur { height: 1px; background: var(--filet); margin: 28px 0 12px; }
    @media (max-width: 900px) { .ecran { grid-template-columns: 1fr; } .gauche { padding: 28px 20px; } .accroche h1 { font-size: 32px; } }
  `]
})
export class ConnexionComponent {
  private api = inject(ApiService);
  private auth = inject(AuthService);
  private cfg = inject(ConfigService);
  code = this.cfg.config?.organisationParDefaut ?? '';
  erreur = signal<string | null>(null);
  attente = signal(false);

  async continuer() {
    this.erreur.set(null);
    this.attente.set(true);
    try {
      const o = await firstValueFrom(this.api.organisation(this.code));
      this.auth.seConnecter(o.realm);
    } catch (e) {
      this.erreur.set((e as { status?: number }).status === 404 ? 'Organisation inconnue ou suspendue.' : messageErreur(e));
    } finally {
      this.attente.set(false);
    }
  }

  plateforme() { this.auth.seConnecter(this.cfg.config.platformRealm); }
}
