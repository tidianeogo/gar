import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ConfigService } from './config.service';
import * as M from './modeles';

/** Accès typé à l'API GAR. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  constructor(private http: HttpClient, private cfg: ConfigService) {}

  private u(p: string) { return this.cfg.api + p; }
  private p(o: Record<string, string | null | undefined>) {
    let h = new HttpParams();
    Object.entries(o).forEach(([k, v]) => { if (v) h = h.set(k, v); });
    return h;
  }

  // ---- public / profil
  organisation(code: string) { return this.http.get<{ code: string; nom: string; realm: string }>(this.u(`/api/public/organisations/${encodeURIComponent(code)}`)); }
  moi() { return this.http.get<M.Moi>(this.u('/api/moi')); }

  // ---- pilotage
  tableauDeBord(noeudId?: string | null, periodeId?: string | null) { return this.http.get<M.Synthese>(this.u('/api/tableau-de-bord'), { params: this.p({ noeudId, periodeId }) }); }
  racines(periodeId?: string | null) { return this.http.get<M.NoeudVue[]>(this.u('/api/noeuds/racines'), { params: this.p({ periodeId }) }); }
  enfants(id: string, periodeId?: string | null) { return this.http.get<M.NoeudVue[]>(this.u(`/api/noeuds/${id}/enfants`), { params: this.p({ periodeId }) }); }
  noeud(id: string, periodeId?: string | null) { return this.http.get<M.DetailNoeud>(this.u(`/api/noeuds/${id}`), { params: this.p({ periodeId }) }); }
  historique(id: string) { return this.http.get<M.PointHistorique[]>(this.u(`/api/noeuds/${id}/historique`)); }
  contribution(periodeId?: string | null) { return this.http.get<M.Maillon[][]>(this.u('/api/contribution'), { params: this.p({ periodeId }) }); }
  alertes(periodeId?: string | null) { return this.http.get<M.AlerteVue[]>(this.u('/api/alertes'), { params: this.p({ periodeId }) }); }
  traiterAlerte(id: string, statut: string, commentaire: string) { return this.http.patch<void>(this.u(`/api/alertes/${id}`), { statut, commentaire }); }
  correlation(periodeId?: string | null) { return this.http.get<M.PointCorrelation[]>(this.u('/api/correlation'), { params: this.p({ periodeId }) }); }

  // ---- référentiel des résultats
  creerNoeud(f: object) { return this.http.post<{ id: string; code: string }>(this.u('/api/noeuds'), f); }
  modifierNoeud(id: string, f: object) { return this.http.patch<{ id: string }>(this.u(`/api/noeuds/${id}`), f); }
  supprimerNoeud(id: string) { return this.http.delete<void>(this.u(`/api/noeuds/${id}`)); }
  planifierPhases(id: string, phases: object[], motif?: string) { return this.http.put<void>(this.u(`/api/noeuds/${id}/phases`), { phases, motif }); }
  ajouterJalon(phaseId: string, f: object) { return this.http.post<{ id: string }>(this.u(`/api/phases/${phaseId}/jalons`), f); }
  supprimerJalon(id: string) { return this.http.delete<void>(this.u(`/api/jalons/${id}`)); }
  ajouterBudget(noeudId: string, f: object) { return this.http.post<{ id: string }>(this.u(`/api/noeuds/${noeudId}/budget`), f); }
  modifierBudget(id: string, f: object) { return this.http.patch<void>(this.u(`/api/budget/${id}`), f); }
  supprimerBudget(id: string) { return this.http.delete<void>(this.u(`/api/budget/${id}`)); }

  // ---- cadre de performance
  perfTableauDeBord() { return this.http.get<M.TableauBordPerf>(this.u('/api/performance/tableau-de-bord')); }
  perfReferentiel() { return this.http.get<M.ReferentielPerf>(this.u('/api/performance/referentiel')); }
  perfCreer(type: 'objectifs' | 'resultats' | 'indicateurs', f: object) { return this.http.post<{ id: string; code: string }>(this.u(`/api/performance/${type}`), f); }
  perfModifier(type: 'objectifs' | 'resultats' | 'indicateurs', id: string, f: object) { return this.http.patch<void>(this.u(`/api/performance/${type}/${id}`), f); }
  perfTransition(type: string, id: string, action: string, f: object = {}) { return this.http.post<void>(this.u(`/api/performance/${type}/${id}/${action}`), f); }
  perfCampagnes() { return this.http.get<M.CampagneVue[]>(this.u('/api/performance/campagnes')); }
  perfChangerPhase(exercice: number, phase: string) { return this.http.put<M.CampagneVue>(this.u(`/api/performance/campagnes/${exercice}/phase`), { phase }); }
  perfCmr(campagne?: number | null) { return this.http.get<M.SyntheseCmr>(this.u('/api/performance/cmr'), { params: this.p({ campagne: campagne?.toString() }) }); }
  perfCmrProgramme(id: string, campagne?: number | null) { return this.http.get<M.ProgrammeCmr>(this.u(`/api/performance/cmr/programmes/${id}`), { params: this.p({ campagne: campagne?.toString() }) }); }
  perfCibles(actionId: string, campagne: number, lignes: object[]) { return this.http.put<void>(this.u(`/api/performance/cmr/actions/${actionId}/cibles`), lignes, { params: this.p({ campagne: String(campagne) }) }); }
  perfComplements(actionId: string, campagne: number, lignes: object[]) { return this.http.put<void>(this.u(`/api/performance/cmr/actions/${actionId}/complements`), lignes, { params: this.p({ campagne: String(campagne) }) }); }
  perfTransitionCmr(actionId: string, objet: string, quoi: string, campagne: number, motif?: string) { return this.http.post<M.EtatVue>(this.u(`/api/performance/cmr/actions/${actionId}/${objet}/${quoi}`), { motif }, { params: this.p({ campagne: String(campagne) }) }); }
  perfVersions(programmeId: string, exercice?: number | null) { return this.http.get<M.Versions>(this.u(`/api/performance/suivi/programmes/${programmeId}/versions`), { params: this.p({ exercice: exercice?.toString() }) }); }
  perfCloturerVersion(programmeId: string, exercice: number) { return this.http.post<{ version: M.VersionVue; avertissements: string[] }>(this.u(`/api/performance/suivi/programmes/${programmeId}/versions/cloturer`), {}, { params: this.p({ exercice: String(exercice) }) }); }
  perfOuvrirVersion(programmeId: string, exercice: number) { return this.http.post<{ version: M.VersionVue; avertissements: string[] }>(this.u(`/api/performance/suivi/programmes/${programmeId}/versions`), {}, { params: this.p({ exercice: String(exercice) }) }); }
  perfSuivi(programmeId: string, exercice?: number | null, version?: number | null) { return this.http.get<M.SuiviProgramme>(this.u(`/api/performance/suivi/programmes/${programmeId}`), { params: this.p({ exercice: exercice?.toString(), version: version?.toString() }) }); }
  perfSaisirSuivi(actionId: string, exercice: number, f: object) { return this.http.put<M.ActionSuivi>(this.u(`/api/performance/suivi/actions/${actionId}`), f, { params: this.p({ exercice: String(exercice) }) }); }
  perfTransitionSuivi(actionId: string, quoi: string, exercice: number, motif?: string) { return this.http.post<M.ActionSuivi>(this.u(`/api/performance/suivi/actions/${actionId}/${quoi}`), { motif }, { params: this.p({ exercice: String(exercice) }) }); }
  // ---- rédaction des documents
  documents(campagne?: number | null) { return this.http.get<M.DocumentsCampagne>(this.u('/api/redaction/documents'), { params: this.p({ campagne: campagne?.toString() }) }); }
  ouvrirDocuments(campagne: number) { return this.http.post<{ campagne: number; crees: string[] }>(this.u('/api/redaction/documents/ouvrir'), {}, { params: this.p({ campagne: String(campagne) }) }); }
  document(id: string) { return this.http.get<M.DocumentVue>(this.u(`/api/redaction/documents/${id}`)); }
  transitionDocument(id: string, quoi: string, motif?: string) { return this.http.post<M.DocumentVue>(this.u(`/api/redaction/documents/${id}/${quoi}`), { motif }); }
  exportDocument(id: string, format: 'pdf' | 'docx') { return this.http.get(this.u(`/api/redaction/documents/${id}/export`), { params: this.p({ format }), responseType: 'blob', observe: 'response' }); }
  commenterDocument(id: string, sectionId: string | null, texte: string) { return this.http.post<void>(this.u(`/api/redaction/documents/${id}/commentaires`), { sectionId, texte }); }
  traiterCommentaire(id: string) { return this.http.post<void>(this.u(`/api/redaction/commentaires/${id}/traiter`), {}); }
  enregistrerSection(id: string, contenu: string) { return this.http.put<void>(this.u(`/api/redaction/sections/${id}`), { contenu }); }
  transitionSection(id: string, quoi: string, motif?: string) { return this.http.post<void>(this.u(`/api/redaction/sections/${id}/${quoi}`), { motif }); }
  reattribuerSection(id: string, utilisateurId: string) { return this.http.put<void>(this.u(`/api/redaction/sections/${id}/redacteur`), { utilisateurId }); }
  ajouterTableau(sectionId: string, code: string, parametres: Record<string, string> = {}) { return this.http.post<void>(this.u(`/api/redaction/sections/${sectionId}/tableaux`), { code, parametres }); }
  retirerTableau(id: string) { return this.http.delete<void>(this.u(`/api/redaction/tableaux/${id}`)); }
  gabarits() { return this.http.get<M.GabaritsVue>(this.u('/api/redaction/gabarits')); }
  nouveauGabarit(type: string) { return this.http.post<M.GabaritVue>(this.u('/api/redaction/gabarits'), {}, { params: this.p({ type }) }); }
  modifierGabarit(id: string, campagneDebut: number, sections: object[]) { return this.http.put<M.GabaritVue>(this.u(`/api/redaction/gabarits/${id}`), { campagneDebut, sections }); }
  activerGabarit(id: string) { return this.http.post<M.GabaritVue>(this.u(`/api/redaction/gabarits/${id}/activer`), {}); }

  // ---- travail
  validationsGar() { return this.http.get<M.ValidationAttente[]>(this.u('/api/travail/validations')); }
  historiqueGar(objet?: string | null, q?: string | null) { return this.http.get<M.EvenementGar[]>(this.u('/api/travail/historique'), { params: this.p({ objet, q }) }); }

  perfSyntheseIndicateurs(programmeId: string, exercice?: number | null) { return this.http.get<M.SyntheseIndicateurs>(this.u(`/api/performance/synthese-indicateurs/${programmeId}`), { params: this.p({ exercice: exercice?.toString() }) }); }

  // ---- saisies et validation
  taches(periodeId?: string | null) { return this.http.get<M.Tache[]>(this.u('/api/saisies/taches'), { params: this.p({ periodeId }) }); }
  avancement(noeudId: string, periodeId?: string | null) { return this.http.get<M.AvancementVue>(this.u('/api/saisies/avancement'), { params: this.p({ noeudId, periodeId }) }); }
  enregistrerAvancement(f: object) { return this.http.put<M.AvancementVue>(this.u('/api/saisies/avancement'), f); }
  soumettreAvancement(id: string) { return this.http.post<M.AvancementVue>(this.u(`/api/saisies/avancement/${id}/soumettre`), {}); }
  decaissements(noeudId: string, periodeId?: string | null) { return this.http.get<M.DecaissementsVue>(this.u('/api/saisies/decaissement'), { params: this.p({ noeudId, periodeId }) }); }
  enregistrerDecaissement(f: object) { return this.http.put<M.DecaissementsVue>(this.u('/api/saisies/decaissement'), f); }
  soumettreDecaissement(id: string) { return this.http.post<M.DecaissementsVue>(this.u(`/api/saisies/decaissement/${id}/soumettre`), {}); }
  supprimerDecaissement(id: string) { return this.http.delete<void>(this.u(`/api/saisies/decaissement/${id}`)); }
  aValider(periodeId?: string | null) { return this.http.get<M.AValider[]>(this.u('/api/validations'), { params: this.p({ periodeId }) }); }
  decider(objetType: string, objetId: string, decision: string, motif?: string) { return this.http.post<void>(this.u('/api/validations'), { objetType, objetId, decision, motif }); }
  contester(objetType: string, objetId: string, motif: string) { return this.http.post<void>(this.u('/api/contestations'), { objetType, objetId, motif }); }
  deposerPiece(objetType: string, objetId: string, fichier: File, lat?: number, lon?: number, categorie?: string) {
    const fd = new FormData();
    fd.append('objetType', objetType); fd.append('objetId', objetId); fd.append('fichier', fichier);
    if (categorie) fd.append('categorie', categorie);
    if (lat != null) fd.append('latitude', String(lat));
    if (lon != null) fd.append('longitude', String(lon));
    return this.http.post<{ id: string }>(this.u('/api/pieces'), fd);
  }
  lienPiece(id: string) { return this.http.get<{ url: string }>(this.u(`/api/pieces/${id}/lien`)); }
  supprimerPiece(id: string) { return this.http.delete<void>(this.u(`/api/pieces/${id}`)); }

  // ---- gouvernance (v0.2)
  referentielGouvernance() { return this.http.get<M.ReferentielGouvernance>(this.u('/api/gouvernance/referentiel')); }
  suiviGouvernance(periodeId?: string | null) { return this.http.get<M.ComiteVue[]>(this.u('/api/gouvernance/suivi'), { params: this.p({ periodeId }) }); }
  comites(noeudId: string, periodeId?: string | null) { return this.http.get<M.ComitesNoeud>(this.u(`/api/noeuds/${noeudId}/comites`), { params: this.p({ periodeId }) }); }
  creerComite(noeudId: string, f: object) { return this.http.post<{ id: string }>(this.u(`/api/noeuds/${noeudId}/comites`), f); }
  modifierComite(id: string, f: object) { return this.http.patch<void>(this.u(`/api/comites/${id}`), f); }
  planifierReunion(comiteId: string, f: object) { return this.http.post<{ id: string }>(this.u(`/api/comites/${comiteId}/reunions`), f); }
  genererCalendrier(comiteId: string) { return this.http.post<{ reunionsPlanifiees: number }>(this.u(`/api/comites/${comiteId}/calendrier`), {}); }
  modifierReunion(id: string, f: object) { return this.http.patch<void>(this.u(`/api/reunions/${id}`), f); }
  supprimerReunion(id: string) { return this.http.delete<void>(this.u(`/api/reunions/${id}`)); }

  // ---- livrables (v0.2)
  livrables(noeudId: string) { return this.http.get<M.LivrablesNoeud>(this.u(`/api/noeuds/${noeudId}/livrables`)); }
  creerLivrable(noeudId: string, f: object) { return this.http.post<{ id: string }>(this.u(`/api/noeuds/${noeudId}/livrables`), f); }
  modifierLivrable(id: string, f: object) { return this.http.patch<void>(this.u(`/api/livrables/${id}`), f); }
  supprimerLivrable(id: string) { return this.http.delete<void>(this.u(`/api/livrables/${id}`)); }
  soumettreLivrable(id: string) { return this.http.post<M.LivrableVue>(this.u(`/api/livrables/${id}/soumettre`), {}); }
  deciderLivrable(id: string, decision: string, motif?: string) { return this.http.post<M.LivrableVue>(this.u(`/api/livrables/${id}/decision`), { decision, motif }); }
  suiviLivrables() { return this.http.get<M.SuiviLivrables>(this.u('/api/livrables/suivi')); }

  // ---- administration des accès
  unites() { return this.http.get<M.UniteVue[]>(this.u('/api/admin/acces/unites')); }
  creerUnite(f: object) { return this.http.post(this.u('/api/admin/acces/unites'), f); }
  modifierUnite(id: string, f: object) { return this.http.put(this.u(`/api/admin/acces/unites/${id}`), f); }
  supprimerUnite(id: string) { return this.http.delete(this.u(`/api/admin/acces/unites/${id}`)); }
  utilisateurs() { return this.http.get<M.UtilisateurVue[]>(this.u('/api/admin/acces/utilisateurs')); }
  creerUtilisateur(f: object) { return this.http.post<{ id: string; identifiant: string; motDePasseTemporaire: string | null }>(this.u('/api/admin/acces/utilisateurs'), f); }
  modifierUtilisateur(id: string, f: object) { return this.http.patch(this.u(`/api/admin/acces/utilisateurs/${id}`), f); }
  reinitialiserMotDePasse(id: string) { return this.http.post<{ motDePasseTemporaire?: string; message?: string }>(this.u(`/api/admin/acces/utilisateurs/${id}/mot-de-passe`), {}); }
  affectations(utilisateurId?: string | null, noeudId?: string | null) { return this.http.get<M.AffectationVue[]>(this.u('/api/admin/acces/affectations'), { params: this.p({ utilisateurId, noeudId }) }); }
  affecter(f: object) { return this.http.post(this.u('/api/admin/acces/affectations'), f); }
  retirerAffectation(id: string) { return this.http.delete(this.u(`/api/admin/acces/affectations/${id}`)); }
  roles() { return this.http.get<M.RoleRef[]>(this.u('/api/admin/acces/roles')); }
  noeudsRef() { return this.http.get<M.NoeudRef[]>(this.u('/api/admin/acces/noeuds')); }
  syntheseAcces() { return this.http.get<Record<string, unknown>>(this.u('/api/admin/acces/synthese')); }

  // ---- paramétrage
  niveaux() { return this.http.get<M.NiveauVue[]>(this.u('/api/admin/parametrage/niveaux')); }
  renommerNiveau(id: string, f: object) { return this.http.put(this.u(`/api/admin/parametrage/niveaux/${id}`), f); }
  ajouterNiveau(f: object) { return this.http.post(this.u('/api/admin/parametrage/niveaux'), f); }
  supprimerNiveau(id: string) { return this.http.delete(this.u(`/api/admin/parametrage/niveaux/${id}`)); }
  modeles() { return this.http.get<M.ModeleVue[]>(this.u('/api/admin/parametrage/modeles')); }
  creerModele(f: object) { return this.http.post<M.ModeleVue>(this.u('/api/admin/parametrage/modeles'), f); }
  modifierModele(id: string, f: object) { return this.http.put<M.ModeleVue>(this.u(`/api/admin/parametrage/modeles/${id}`), f); }
  parametres() { return this.http.get<M.ParametreVue[]>(this.u('/api/admin/parametrage/parametres')); }
  modifierParametre(cle: string, valeur: string) { return this.http.put<M.ParametreVue[]>(this.u(`/api/admin/parametrage/parametres/${cle}`), { valeur }); }
  periodesAdmin() { return this.http.get<M.Periode[]>(this.u('/api/admin/parametrage/periodes')); }
  genererPeriodes(f: object) { return this.http.post<M.Periode[]>(this.u('/api/admin/parametrage/periodes/generer'), f); }
  statutPeriode(id: string, statut: string) { return this.http.patch<M.Periode>(this.u(`/api/admin/parametrage/periodes/${id}`), { statut }); }
  recalculer(periodeId: string) { return this.http.post<{ noeudsRecalcules: number }>(this.u(`/api/admin/parametrage/periodes/${periodeId}/recalcul`), {}); }
  typesComites() { return this.http.get<M.TypeComiteVue[]>(this.u('/api/admin/parametrage/types-comites')); }
  creerTypeComite(f: object) { return this.http.post<M.TypeComiteVue>(this.u('/api/admin/parametrage/types-comites'), f); }
  modifierTypeComite(id: string, f: object) { return this.http.put<M.TypeComiteVue>(this.u(`/api/admin/parametrage/types-comites/${id}`), f); }
  incompatibilites() { return this.http.get<M.Incompatibilite[]>(this.u('/api/admin/parametrage/incompatibilites')); }
  ajouterIncompatibilite(f: object) { return this.http.post(this.u('/api/admin/parametrage/incompatibilites'), f); }
  retirerIncompatibilite(id: string) { return this.http.delete(this.u(`/api/admin/parametrage/incompatibilites/${id}`)); }
  modelesPortail() { return this.http.get<M.ModeleVue[]>(this.u('/api/referentiel/modeles')); }
  unitesPortail() { return this.http.get<M.UniteVue[]>(this.u('/api/referentiel/unites')); }

  // ---- audit
  journal(n = 200) { return this.http.get<M.JournalAudit[]>(this.u('/api/admin/audit/journal'), { params: { n } }); }
  verifierJournal() { return this.http.get<{ integre: boolean; premiereEntreeAlteree?: number }>(this.u('/api/admin/audit/verifier')); }

  // ---- plateforme
  organisations() { return this.http.get<M.Organisation[]>(this.u('/api/plateforme/organisations')); }
  creerOrganisation(f: object) { return this.http.post<{ organisation: M.Organisation; motDePasseTemporaire: string | null }>(this.u('/api/plateforme/organisations'), f); }
  modifierOrganisation(id: string, f: object) { return this.http.patch<M.Organisation>(this.u(`/api/plateforme/organisations/${id}`), f); }
  santePlateforme() { return this.http.get<Record<string, unknown>>(this.u('/api/plateforme/sante')); }
  journalPlateforme() { return this.http.get<M.JournalAudit[]>(this.u('/api/plateforme/journal')); }
}

/** Message d'erreur lisible à partir d'une réponse de l'API. */
export function messageErreur(e: unknown): string {
  const x = e as { error?: { detail?: string; message?: string }; status?: number; message?: string };
  if (x?.error?.detail) return x.error.detail;
  if (x?.status === 0) return 'Le serveur GAR est injoignable.';
  if (x?.status === 403) return 'Action non autorisée pour votre profil.';
  return x?.error?.message || x?.message || 'Erreur inattendue';
}

export type { Observable };
