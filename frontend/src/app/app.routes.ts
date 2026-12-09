import { Routes } from '@angular/router';
import { connecte, module, portail } from './core/guards';
import { ShellComponent } from './shell/shell.component';

export const routes: Routes = [
  { path: 'connexion', loadComponent: () => import('./pages/connexion/connexion.component').then(m => m.ConnexionComponent) },
  {
    path: '', component: ShellComponent, canActivate: [connecte],
    children: [
      { path: '', pathMatch: 'full', canActivate: [portail], loadComponent: () => import('./pages/tableau-de-bord/tableau-de-bord.component').then(m => m.TableauDeBordComponent) },
      { path: 'arbre', canActivate: [portail], loadComponent: () => import('./pages/arbre/arbre.component').then(m => m.ArbreComponent) },
      { path: 'noeud/:id', canActivate: [portail], loadComponent: () => import('./pages/noeud/noeud.component').then(m => m.NoeudComponent) },
      { path: 'contribution', canActivate: [portail], loadComponent: () => import('./pages/contribution/contribution.component').then(m => m.ContributionComponent) },
      { path: 'alertes', canActivate: [portail], loadComponent: () => import('./pages/alertes/alertes.component').then(m => m.AlertesComponent) },
      { path: 'gouvernance', canActivate: [portail], loadComponent: () => import('./pages/gouvernance/gouvernance.component').then(m => m.GouvernanceComponent) },
      { path: 'correlation', canActivate: [portail], loadComponent: () => import('./pages/correlation/correlation.component').then(m => m.CorrelationComponent) },
      { path: 'saisies', canActivate: [portail], loadComponent: () => import('./pages/saisies/saisies.component').then(m => m.SaisiesComponent) },
      { path: 'saisies/avancement/:noeudId', canActivate: [portail], loadComponent: () => import('./pages/saisies/saisie-avancement.component').then(m => m.SaisieAvancementComponent) },
      { path: 'saisies/decaissement/:noeudId', canActivate: [portail], loadComponent: () => import('./pages/saisies/saisie-decaissement.component').then(m => m.SaisieDecaissementComponent) },
      { path: 'validations', canActivate: [portail], loadComponent: () => import('./pages/validations/validations.component').then(m => m.ValidationsComponent) },
      { path: 'performance', canActivate: [portail], loadComponent: () => import('./pages/performance/tableau-perf.component').then(m => m.TableauPerfComponent) },
      { path: 'performance/referentiel', canActivate: [portail], loadComponent: () => import('./pages/performance/referentiel-perf.component').then(m => m.ReferentielPerfComponent) },
      { path: 'performance/cmr', canActivate: [portail], loadComponent: () => import('./pages/performance/cmr.component').then(m => m.CmrComponent) },
      { path: 'performance/cmr/:programmeId', canActivate: [portail], loadComponent: () => import('./pages/performance/cmr.component').then(m => m.CmrComponent) },
      { path: 'performance/suivi', canActivate: [portail], loadComponent: () => import('./pages/performance/suivi-perf.component').then(m => m.SuiviPerfComponent) },
      { path: 'documents/pap', canActivate: [portail], data: { type: 'PAP' }, loadComponent: () => import('./pages/documents/documents.component').then(m => m.DocumentsComponent) },
      { path: 'documents/dppd', canActivate: [portail], data: { type: 'DPPD' }, loadComponent: () => import('./pages/documents/documents.component').then(m => m.DocumentsComponent) },
      { path: 'documents/:id', canActivate: [portail], loadComponent: () => import('./pages/documents/document.component').then(m => m.DocumentComponent) },
      { path: 'travail/validations', canActivate: [portail], loadComponent: () => import('./pages/travail/validations-gar.component').then(m => m.ValidationsGarComponent) },
      { path: 'travail/historique', canActivate: [portail], loadComponent: () => import('./pages/travail/historique.component').then(m => m.HistoriqueComponent) },
      { path: 'admin/gabarits', canActivate: [portail], loadComponent: () => import('./pages/gabarits/gabarits.component').then(m => m.GabaritsComponent) },
      { path: 'admin/acces', canActivate: [module('ADMIN_ACCES')], loadComponent: () => import('./pages/admin-acces/admin-acces.component').then(m => m.AdminAccesComponent) },
      { path: 'admin/parametrage', canActivate: [module('ADMIN_FONCTIONNEL')], loadComponent: () => import('./pages/admin-parametrage/admin-parametrage.component').then(m => m.AdminParametrageComponent) },
      { path: 'admin/audit', canActivate: [module('AUDITEUR', 'ADMIN_ACCES', 'ADMIN_FONCTIONNEL')], loadComponent: () => import('./pages/admin-audit/admin-audit.component').then(m => m.AdminAuditComponent) },
      { path: 'plateforme', canActivate: [module('SUPER_ADMIN')], loadComponent: () => import('./pages/plateforme/plateforme.component').then(m => m.PlateformeComponent) },
    ]
  },
  { path: '**', redirectTo: '' }
];
