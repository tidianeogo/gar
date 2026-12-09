// Types échangés avec l'API GAR.

export interface Periode { id: string; type: string; code: string; libelle: string; debut: string; fin: string; limiteSaisie: string; statut: string; }

export interface SeuilsIeb { haut: number; aligne: number; vigilance: number; }

export interface Moi {
  plateforme: boolean;
  id?: string;
  identifiant: string;
  nomComplet: string;
  fonction?: string;
  modules: string[];
  organisation?: { code: string; nom: string; type: string; devise: string };
  affectations?: { role: string; roleLibelle: string; noeudId: string; noeud: string }[];
  niveaux?: { rang: number; libelle: string; libellePluriel: string; porteSaisie: boolean }[];
  periodes?: Periode[];
  periodeCourante?: string;
  seuilsIeb?: SeuilsIeb;
  circuitValidation?: number;
  seuilRegularite?: number;
  deblocagePaiements?: string;
}

export interface Conso {
  appStrategique: number | null; appBudgetaire: number | null; appPrevu: number | null;
  budgetReference: number; montantEngage: number; montantLiquide: number; montantPaye: number; montantConsomme: number;
  tcb: number | null; ieb: number | null; bandeIeb: string; completudeSaisie: number | null;
  nbSaisiesAttendues: number; nbSaisiesRecues: number; nbEnfantsEnAlerte: number; calculeLe: string | null;
  reunionsAttendues: number; reunionsConformes: number; tauxRegularite: number | null;
  tauxLivrables: number | null; nbLivrables: number; nbLivrablesValides: number; nbLivrablesRetard: number;
}

export interface NoeudVue {
  id: string; parentId: string | null; code: string; libelle: string; niveau: string; niveauRang: number;
  porteSaisie: boolean; poidsStrategique: number; statut: string; debutPrevu: string | null; finPrevue: string | null;
  nbEnfants: number; conso: Conso | null; acces: 'COMPLET' | 'ASCENDANT';
}

export interface JalonVue { id: string; libelle: string; poidsDansPhase: number; datePrevue: string | null; preuveRequise: boolean; }
export interface PhaseVue { id: string; rang: number; code: string; libelle: string; poids: number; debutPrevu: string | null; finPrevue: string | null; jalons: JalonVue[]; }
export interface BudgetVue { id: string; exercice: number; libelle: string; sourceFinancement: string; montantInitial: number; montantRevise: number; aeInitial: number; aeRevise: number; }
export interface ActeurVue { role: string; roleLibelle: string; nom: string; herite: boolean; }

export interface DetailNoeud {
  noeud: NoeudVue; description: string | null; typeResultat: string | null; modelePhasageId: string | null; modelePhasage: string | null;
  uniteOrgId: string | null; uniteOrg: string | null; ancetres: NoeudVue[]; enfants: NoeudVue[]; phases: PhaseVue[];
  budget: BudgetVue[]; acteurs: ActeurVue[]; permissions: string[]; roles: string[]; blocagesPlanification: string[];
}

export interface PointHistorique { periodeId: string; periode: string; fin: string; app: number | null; appPrevu: number | null; tcb: number | null; ieb: number | null; bande: string | null; montantConsomme: number | null; tauxRegularite: number | null; tauxLivrables: number | null; }

export interface AlerteVue { id: string; noeudId: string; noeud: string; gravite: string; code: string; message: string; statut: string; commentaire: string | null; creeLe: string; }

export interface Synthese {
  titre: string; niveau: string; noeudId: string | null; periodeId: string; periode: string; conso: Conso | null;
  elements: NoeudVue[]; alertes: AlerteVue[]; historique: PointHistorique[]; seuils: SeuilsIeb;
}

export interface Maillon { noeud: NoeudVue; partDansParent: number; partDansRacine: number; }

export interface PointCorrelation { noeudId: string; code: string; libelle: string; app: number | null; tcb: number | null; ieb: number | null; bande: string; budget: number; }

// ---- saisies
export interface Tache { noeudId: string; code: string; libelle: string; chemin: string; type: 'AVANCEMENT' | 'DECAISSEMENT'; declId: string | null; statut: string; limite: string; modifieLe: string | null; }
export interface ValidationVue { etape: number; validateur: string; decision: string; motif: string | null; horodatage: string; }
export interface PieceVue { id: string; nomFichier: string; typeMime: string; taille: number; empreinteSha256: string; latitude: number | null; longitude: number | null; deposeLe: string; categorie: string | null; }
export interface JalonSaisie { id: string; libelle: string; poidsDansPhase: number; datePrevue: string | null; preuveRequise: boolean; franchiAvant: boolean; franchi: boolean; }
export interface PhaseSaisie { phaseId: string; code: string; libelle: string; poids: number; tauxPrecedent: number; taux: number; mode: string; jalons: JalonSaisie[]; }
export interface AvancementVue {
  id: string | null; noeudId: string; noeud: string; periodeId: string; periode: string; agent: string | null; statut: string; version: number;
  commentaire: string | null; appDeclare: number | null; appPrecedent: number; phases: PhaseSaisie[]; validations: ValidationVue[]; pieces: PieceVue[]; modifiable: boolean;
}
export interface LigneBudgetSaisie { id: string; libelle: string; sourceFinancement: string; montantReference: number; payeCumulAvant: number; }
export interface DecaissementVue {
  id: string; ligneBudgetId: string; ligneBudget: string; agent: string; montantEngage: number; montantLiquide: number; montantPaye: number;
  referenceComptable: string | null; statut: string; version: number; commentaire: string | null; validations: ValidationVue[]; pieces: PieceVue[]; modifiable: boolean;
}
export interface DecaissementsVue { noeudId: string; noeud: string; periodeId: string; periode: string; devise: string; lignes: LigneBudgetSaisie[]; declarations: DecaissementVue[]; deblocage: Deblocage | null; }

// ---- livrables (v0.2)
export interface Deblocage {
  mode: 'PRORATA' | 'ECHEANCE' | 'DESACTIVE'; budgetReference: number; avanceDemarrage: number | null; partDebloquee: number | null;
  plafond: number | null; payeCumul: number; disponible: number | null; suspendu: boolean; blocages: string[]; livrablesAValider: string[];
}
export interface LivrableVue {
  id: string; noeudId: string; noeud: string; code: string | null; libelle: string; description: string | null; typeLivrable: string | null;
  poids: number; echeance: string | null; conditionnePaiement: boolean; preuveRequise: boolean; statut: string; enRetard: boolean;
  soumisPar: string | null; soumisLe: string | null; validePar: string | null; valideLe: string | null; motif: string | null;
  pieces: PieceVue[]; validations: ValidationVue[]; modifiable: boolean; peutSoumettre: boolean; peutDecider: boolean;
}
export interface LivrablesNoeud { noeudId: string; noeud: string; sommePoids: number; livrables: LivrableVue[]; deblocage: Deblocage; peutDefinir: boolean; }
export interface SuiviLivrables { aValider: LivrableVue[]; enRetard: LivrableVue[]; }

// ---- gouvernance (v0.2)
export interface TypeComiteVue { id: string; code: string; libelle: string; niveauRang: number; niveau: string; frequenceMois: number; documentsObligatoires: string[]; delaiCrJours: number; actif: boolean; }
export interface ReferentielGouvernance { types: TypeComiteVue[]; documents: Record<string, string>; }
export interface ReunionVue {
  id: string; datePrevue: string; dateTenue: string | null; statut: string; lieu: string | null; ordreDuJour: string | null; decisions: string | null;
  nbParticipants: number | null; conforme: boolean; enRetard: boolean; documentsManquants: string[]; pieces: PieceVue[];
}
export interface ComiteVue {
  id: string; noeudId: string; noeud: string; type: string; typeLibelle: string; libelle: string; frequenceMois: number; documentsObligatoires: string[];
  delaiCrJours: number; president: string | null; secretariat: string | null; membres: string | null; dateInstallation: string; actif: boolean;
  reunionsAttendues: number; reunionsConformes: number; tauxRegularite: number | null; prochaineReunion: string | null; reunions: ReunionVue[]; peutGerer: boolean;
}
export interface ComitesNoeud { noeudId: string; niveauRang: number; typesPossibles: TypeComiteVue[]; comites: ComiteVue[]; peutGerer: boolean; }
export interface AValider {
  noeudId: string; code: string; libelle: string; periodeId: string; periode: string; avancement: AvancementVue | null; decaissements: DecaissementVue[];
  appProvisoire: number | null; tcbProvisoire: number | null; iebProvisoire: number | null; bandeProvisoire: string;
  peutValiderAvancement: boolean; peutValiderDecaissement: boolean;
}

// ---- administration
export interface UniteVue { id: string; parentId: string | null; code: string; libelle: string; profondeur: number; nbUtilisateurs: number; }
export interface UtilisateurVue {
  id: string; identifiant: string; email: string | null; prenom: string | null; nom: string | null; nomComplet: string; fonction: string | null;
  uniteOrgId: string | null; unite: string | null; superieurId: string | null; superieur: string | null; modules: string[]; statut: string;
  relieKeycloak: boolean; derniereConnexion: string | null; nbAffectations: number;
}
export interface AffectationVue { id: string; utilisateurId: string; utilisateur: string; role: string; roleLibelle: string; noeudId: string | null; noeud: string; niveau: string | null; inclutDescendants: boolean; debut: string; fin: string | null; active: boolean; }
export interface NoeudRef { id: string; parentId: string | null; code: string; libelle: string; niveau: string; profondeur: number; porteSaisie: boolean; }
export interface RoleRef { code: string; libelle: string; permissions: string[]; }
export interface NiveauVue { id: string; rang: number; code: string; libelle: string; libellePluriel: string; porteSaisie: boolean; utilise: boolean; }
export interface ModeleVue { id: string; code: string; libelle: string; actif: boolean; phases: { id?: string; rang?: number; etape: string; code: string; libelle: string; poids: number }[]; }
export interface ParametreVue { cle: string; libelle: string; description: string; type: string; options: string | null; valeur: string; valeurDefaut: string; aValider: boolean; modifie: boolean; version: number; modifiePar: string | null; modifieLe: string | null; }
export interface Incompatibilite { id: string; roleA: string; roleB: string; portee: string; motif: string | null; }
export interface JournalAudit { id: number; acteur: string; action: string; objetType: string | null; objetId: string | null; details: string | null; horodatage: string; hashChaine: string; }
export interface Organisation { id: string; code: string; nom: string; type: string; modeIsolement: string; realm: string; tenantParentId: string | null; devise: string; statut: string; quotaUtilisateurs: number; nbUtilisateurs: number; nbNoeuds: number; creeLe: string; }

// ================================================================ Cadre de performance (GAR)
export interface DroitsRef { ecrire: boolean; valider: boolean; retourner: boolean; }
export interface ElementRef {
  id: string; type: string; code: string; libelle: string; statut: string; anneeFinValidite: number | null;
  etat: string; motif: string | null; parentId: string | null; droits: DroitsRef; details: Record<string, any>; prochaineEtape: string | null;
}
/** Gel du référentiel selon la phase de la campagne : LIBRE, CORRECTION (motif requis) ou FIGE. */
export interface GelRef { campagne: number | null; phase: string | null; gel: 'LIBRE' | 'CORRECTION' | 'FIGE'; explication: string; }
export interface AxePnd { codeAxe: string; libelle: string; }
export interface ActionRef { id: string; code: string; libelle: string; objectifSpecifiqueId: string | null; }
export interface ProgrammeRef { id: string; code: string; libelle: string; actions: ActionRef[]; droits: DroitsRef; }
export interface ReferentielPerf {
  programmes: ProgrammeRef[]; objectifs: ElementRef[]; resultats: ElementRef[]; indicateurs: ElementRef[]; droitsMinistere: DroitsRef; gel: GelRef;
  axesPnd: AxePnd[]; sourceCadrage: string; codeMinistere: string;
}
export interface CampagneVue { exercice: number; phase: string; rangPhase: number; saisieOuverte: boolean; modifieLe: string; peutChangerPhase: boolean; phases: string[]; }
export interface EtatVue { etat: string; motif: string | null; soumisLe: string | null; valideLe: string | null; prochaineEtape: string | null; }
export interface SyntheseActionCmr { id: string; code: string; libelle: string; objectifSpecifique: string | null; nbIndicateurs: number; nbCiblesCompletes: number; nbComplementsComplets: number; cibles: EtatVue; complements: EtatVue; }
export interface SyntheseProgrammeCmr { id: string; code: string; libelle: string; nbActions: number; nbIndicateurs: number; nbCiblesCompletes: number; nbComplementsComplets: number; nbActionsValidees: number; actions: SyntheseActionCmr[]; }
export interface SyntheseCmr { campagne: CampagneVue; programmes: SyntheseProgrammeCmr[]; }
export interface CibleVue { reference: number | null; referenceProposee: number | null; estimeeN: number | null; n1: number | null; n2: number | null; n3: number | null; propositionN1: number | null; propositionN2: number | null; propositionN3: number | null; }
export interface IndicateurCmr { id: string; code: string; libelle: string; format: string; unite: string | null; sensSouhaite: string; periodiciteMesure: string; poids: number; cible: CibleVue; complements: Record<string, string>; }
export interface ResultatCmr { id: string; code: string; libelle: string; indicateurs: IndicateurCmr[]; }
/** Crédits AE / CP (double comptabilité UEMOA), lus à la source à chaque affichage. */
export interface Credits { exercice: number; aeLfi: number; cpLfi: number; aeOuverts: number; cpOuverts: number; }
export interface DroitsActionCmr { saisirCibles: boolean; proposerCibles: boolean; saisirComplements: boolean; validerCibles: boolean; validerComplements: boolean; retourner: boolean; soumettreCibles: boolean; reprendreCibles: boolean; }
export interface ActionCmr { id: string; code: string; libelle: string; objectifSpecifiqueCode: string | null; objectifSpecifique: string | null; resultats: ResultatCmr[]; cibles: EtatVue; complements: EtatVue; droits: DroitsActionCmr; credits: Credits[]; }
export interface ProgrammeCmr { id: string; code: string; libelle: string; campagne: CampagneVue; actions: ActionCmr[]; credits: Credits[]; creditsLusLe: string; sourceCredits: string; }
export interface VersionVue { programmeId: string; exercice: number; numero: number; libelle: string; statut: string; ouverteLe: string; clotureeLe: string | null; }
export interface Versions { programmeId: string; exercice: number; versions: VersionVue[]; courante: number | null; peutOuvrir: boolean; prochaine: string | null; peutCloturer: boolean; conditions: string[]; }
export interface TrimestreSuivi { trimestre: number; prevu: number | null; realise: number | null; prevuModifiable: boolean; realiseModifiable: boolean; fige: boolean; ciblePeriode: number | null; atteint: boolean | null; tauxEfficacite: number | null; }
export interface IndicateurSuivi { id: string; code: string; libelle: string; resultatAttendu: string; format: string; unite: string | null; sensSouhaite: string; periodiciteMesure: string; poids: number; reference: number | null; objectifPap: number | null; trimestres: TrimestreSuivi[]; commentaireEcart: string | null; justificationRequise: boolean; progression: number | null; }
export interface ExecutionTrim { trimestre: number; disponible: boolean; aeEngagees: number | null; cpLiquides: number | null; cpPayes: number | null; consomme: number | null; app: number | null; }
export interface BudgetTrim { trimestre: number; prevuAe: number | null; prevuCp: number | null; prevuModifiable: boolean; execution: ExecutionTrim | null; }
export interface Axe { statut: 'VERT' | 'ORANGE' | 'ROUGE' | null; explication: string; }
/** Deux axes (efficacité Teff, efficience Teff / Tfin) ; rythme d'exécution en contexte (AE engagées / ouvertes, CP consommés / ouverts, Δ = Teff − Tfin). */
export interface Appreciation { trimestre: number; efficacite: Axe; efficience: Axe; rythmeExecution: Axe; tauxEfficacite: number | null; tauxEfficaciteBrut: number | null; baseFinanciere: string; tauxFinancier: number | null; tauxFinancierAe: number | null; tauxFinancierCp: number | null; indiceEfficience: number | null; ecartCoherence: number | null; }
export interface ActionSuivi { id: string; code: string; libelle: string; indicateurs: IndicateurSuivi[]; credits: Credits; budget: BudgetTrim[]; appreciation: Appreciation | null; etat: EtatVue | null; peutSaisir: boolean; peutValider: boolean; peutRetourner: boolean; }
export interface SuiviProgramme { id: string; code: string; libelle: string; exercice: number; version: VersionVue | null; versionOuverte: boolean; actions: ActionSuivi[]; }
export interface LigneSynthesePerf { actionId: string; actionCode: string; actionLibelle: string; indicateurId: string; code: string; libelle: string; format: string; unite: string | null; reference: number | null; objectifPap: number | null; n1: number | null; n2: number | null; n3: number | null; trimestreRealise: number | null; dernierRealise: number | null; ecart: number | null; atteint: boolean | null; }
export interface SyntheseIndicateurs { programmeId: string; code: string; libelle: string; exercice: number; version: VersionVue | null; nbIndicateursActifs: number; nbCiblesRenseignees: number; lignes: LigneSynthesePerf[]; appreciations: Record<string, Appreciation>; }
export interface CompteEtats { total: number; brouillon: number; soumis: number; valide: number; obsolete: number; }
export interface SuiviProgrammeResume { id: string; code: string; libelle: string; version: VersionVue | null; nbActions: number; nbValidees: number; efficaces: number; efficientes: number; appreciees: number; }
export interface TableauBordPerf { referentiel: Record<string, CompteEtats>; cmr: SyntheseCmr; exercice: number; suivi: SuiviProgrammeResume[]; gel: GelRef; }

// ================================================================ Rédaction des documents (GAR)
export interface EntreeCatalogue { code: string; titre: string; source: string; usage: string; parametres: string; disponible: boolean; }
export interface LigneTableau { niveau: number; cellules: string[]; }
export interface TableauDonnees { code: string; titre: string; source: string; versionSource: string | null; disponible: boolean; message: string | null; colonnes: string[]; lignes: LigneTableau[]; }
export interface TableauDoc { id: string; code: string; parametres: Record<string, string>; luLe: string | null; versionSource: string | null; fige: boolean; figeLe: string | null; sourceModifiee: boolean; donnees: TableauDonnees; }
export interface DroitsSection { rediger: boolean; soumettre: boolean; integrer: boolean; renvoyer: boolean; reattribuer: boolean; }
export interface SectionDoc {
  id: string; ordre: number; numero: string; titre: string; nature: string; obligatoire: boolean; repetition: string; consigne: string | null;
  noeudId: string | null; redacteurId: string | null; redacteur: string | null; profilRedacteur: string | null; profilLibelle: string;
  contenu: string | null; statut: string; redigee: boolean; aRelire: boolean; signalement: string | null; modifieLe: string | null;
  tableaux: TableauDoc[]; droits: DroitsSection;
}
export interface ControleDoc { code: string; libelle: string; niveau: 'BLOQUANT' | 'AVERTISSEMENT'; satisfait: boolean; }
export interface AlerteDoc { sectionId: string; section: string; tableau: string; figeLe: string | null; }
export interface CommentaireDoc { id: string; sectionId: string | null; auteur: string; casquette: string | null; texte: string; statut: string; evenement: string | null; creeLe: string; }
export interface DroitsDocument { soumettre: boolean; valider: boolean; retourner: boolean; transmettre: boolean; generer: boolean; reattribuer: boolean; commenter: boolean; }
export interface DocumentResume { id: string; code: string; typeDocument: string; campagne: number; programmeId: string | null; programme: string | null; phase: string; statut: string; nbSections: number; nbRedigees: number; nbBloquants: number; sourceModifiee: boolean; valideLe: string | null; gabarit: string; }
export interface DocumentsCampagne { campagne: number; phase: string | null; ouverts: boolean; peutOuvrir: boolean; documents: DocumentResume[]; campagnes: number[]; }
export interface DocumentVue {
  id: string; code: string; typeDocument: string; titre: string; campagne: number; programmeId: string | null; programme: string | null;
  phase: string; phaseCampagne: string | null; statut: string; gabarit: string; soumisLe: string | null; valideLe: string | null; transmisLe: string | null;
  motif: string | null; sections: SectionDoc[]; controles: ControleDoc[]; alertes: AlerteDoc[]; commentaires: CommentaireDoc[];
  droits: DroitsDocument; redacteurs: { id: string; nom: string }[]; catalogue: EntreeCatalogue[]; paps: DocumentResume[];
}
export interface SectionGabaritVue { id: string; ordre: number; numero: string; titre: string; nature: string; obligatoire: boolean; repetition: string; profilRedacteur: string | null; profilLibelle: string; tableaux: string[]; consigne: string | null; }
export interface GabaritVue { id: string; code: string; typeDocument: string; version: number; campagneDebut: number; statut: string; activeLe: string | null; sections: SectionGabaritVue[]; }
export interface GabaritsVue { gabarits: GabaritVue[]; catalogue: EntreeCatalogue[]; peutParametrer: boolean; profils: { code: string; libelle: string }[]; }

// ================================================================ Travail (écrans communs)
export interface ValidationAttente { module: string; objet: string; code: string; libelle: string; perimetre: string | null; etape: string | null; etat: string | null; depuis: string | null; lien: string; }
export interface EvenementGar { id: number; horodatage: string; acteur: string; action: string; objetType: string; objetId: string | null; details: string | null; }
