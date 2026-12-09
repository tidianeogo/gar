import { Pipe, PipeTransform, inject } from '@angular/core';
import { SessionService } from '../core/session.service';

/** Fréquence en mois → « mensuelle », « trimestrielle »… */
export function frequence(m: number): string {
  return ({ 1: 'mensuelle', 2: 'bimestrielle', 3: 'trimestrielle', 4: 'quadrimestrielle', 6: 'semestrielle', 12: 'annuelle' } as Record<number, string>)[m] ?? `tous les ${m} mois`;
}

const nf = (d: number) => new Intl.NumberFormat('fr-FR', { minimumFractionDigits: d, maximumFractionDigits: d });

/** 42.0833 → « 42,1 % » */
@Pipe({ name: 'pct', standalone: true })
export class PctPipe implements PipeTransform {
  transform(v: number | null | undefined, d = 1): string {
    return v == null ? '–' : nf(d).format(Number(v)) + ' %';
  }
}

/** 0.8094 → « 0,81 » */
@Pipe({ name: 'ieb', standalone: true })
export class IebPipe implements PipeTransform {
  transform(v: number | null | undefined): string { return v == null ? 'n.a.' : nf(2).format(Number(v)); }
}

/** 260 000 000 → « 260 M » ; option complète pour l'affichage exact. */
@Pipe({ name: 'montant', standalone: true })
export class MontantPipe implements PipeTransform {
  private session = inject(SessionService);
  transform(v: number | null | undefined, complet = false, devise = false): string {
    if (v == null) return '–';
    const n = Number(v);
    const suffixe = devise ? ' ' + this.session.devise() : '';
    if (complet) return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(n) + suffixe;
    if (Math.abs(n) >= 1e9) return nf(2).format(n / 1e9) + ' Md' + suffixe;
    if (Math.abs(n) >= 1e6) return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format(n / 1e6) + ' M' + suffixe;
    return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(n) + suffixe;
  }
}

const LIBELLES: Record<string, string> = {
  ALIGNE: 'Aligné', VIGILANCE: 'Vigilance', CRITIQUE: 'Critique', A_VERIFIER: 'À vérifier', NON_APPLICABLE: 'Non applicable',
  BROUILLON: 'Brouillon', SOUMISE: 'Soumise', A_COMPLETER: 'À compléter', VALIDEE_N1: 'Validée (1er niveau)', VALIDEE: 'Validée',
  REJETEE: 'Rejetée', CONTESTEE: 'Contestée', FIGEE: 'Figée', REMPLACEE: 'Remplacée', A_SAISIR: 'À saisir',
  OUVERTE: 'Ouverte', PRISE_EN_CHARGE: 'Prise en charge', CLOSE: 'Close', PREVUE: 'Prévue', EN_VALIDATION: 'En validation', CLOTUREE: 'Clôturée',
  ACTIF: 'Actif', DESACTIVE: 'Désactivé', EN_ATTENTE: 'En attente', SUSPENDU: 'Suspendu',
  PLANIFIE: 'Planifié', EN_COURS: 'En cours', CLOS: 'Clos',
  AVANCEMENT: 'Avancement physique', DECAISSEMENT: 'Décaissement',
  IEB_HORS_BANDE: 'IEB hors bande', DECAISSEMENT_SANS_PROGRESSION: 'Décaissements sans progression',
  PROGRESSION_SANS_DECAISSEMENT: 'Progression sans décaissement', ECART_PLANNING: 'Écart au planning', SAISIE_MANQUANTE: 'Saisie manquante',
  ADMINISTRATION_PUBLIQUE: 'Administration publique', ENTREPRISE_PUBLIQUE: 'Entreprise publique', ENTREPRISE_PRIVEE: 'Entreprise privée', ONG: 'ONG / projet',
  MUTUALISE: 'Mutualisé', BASE_DEDIEE: 'Base dédiée', INSTANCE_DEDIEE: 'Instance dédiée',
  ADMIN_ACCES: 'Administration des accès', ADMIN_FONCTIONNEL: 'Administration fonctionnelle', AUDITEUR: 'Exploitation et audit', SUPER_ADMIN: 'Super-administration',
  MEME_NOEUD: 'Sur le même nœud', GLOBAL: 'Partout',
  VALIDE: 'Validé', REJETE: 'Rejeté', CONTESTE: 'Contesté', A_COMPLETER_D: 'À compléter',
  // v0.2 : gouvernance et livrables
  GOUVERNANCE_IRREGULIERE: 'Gouvernance irrégulière', LIVRABLE_EN_RETARD: 'Livrable en retard',
  PLANIFIEE: 'Planifiée', TENUE: 'Tenue', REPORTEE: 'Reportée', ANNULEE: 'Annulée',
  PREVU: 'Prévu', SOUMIS: 'Soumis',
  PILOTAGE: 'Comité de pilotage', PROJET: 'Comité projet', TECHNIQUE: 'Comité technique',
  CONVOCATION: 'Convocation', ORDRE_DU_JOUR: 'Ordre du jour', LISTE_PRESENCE: 'Liste de présence', COMPTE_RENDU: 'Compte rendu',
  RELEVE_DECISIONS: 'Relevé de décisions', RAPPORT_AVANCEMENT: "Rapport d'avancement", PRESENTATION: 'Support de présentation', AUTRE: 'Autre document',
  LIVRABLE: 'Livrable', RAPPORT: 'Rapport', ETUDE: 'Étude', OUVRAGE: 'Ouvrage / réception', LOGICIEL: 'Logiciel', FORMATION: 'Formation',
  PRORATA: 'Au prorata des poids validés', ECHEANCE: 'Livrables échus seulement',
  // GAR : cadre de performance
  OBSOLETE: 'Obsolète', VERT: 'Vert', ORANGE: 'Orange', ROUGE: 'Rouge', PROPOSE: 'Proposé (RACTION)', ACTUALISATION_REFERENTIEL: 'Actualisation du référentiel', VALIDE_SECTORIEL: 'Validé (sectoriel)', GENERAL: 'Objectif général', SPECIFIQUE: 'Objectif spécifique',
  RESULTAT: 'Résultat attendu', INDICATEUR: 'Indicateur', NOMBRE: 'Nombre', POURCENTAGE: 'Pourcentage', DATE: 'Date',
  HAUSSE: 'À la hausse', BAISSE: 'À la baisse', TRIMESTRIELLE: 'Trimestrielle', SEMESTRIELLE: 'Semestrielle',
  CADRE_STRATEGIQUE: 'Cadre stratégique (DPBEP)', VERSION_INITIALE: 'Version initiale', VERSION_ACTUALISEE: 'Version actualisée',
  VERSION_PLF: 'Version PLF', VERSION_LFI: 'Version finale (LFI)',
  AXE_PND: 'Axe du PND', MODE_CALCUL: 'Mode de calcul', METHODE_COLLECTE: 'Méthode de collecte', SOURCE_DONNEES: 'Source des données',
  PERIODICITE_COLLECTE: 'Périodicité de collecte', RESPONSABLE_COLLECTE: 'Responsable de la collecte',
  CIBLES: 'Cibles', COMPLEMENTS: 'Compléments', SUIVI: 'Suivi trimestriel', INDICATEURS: 'Indicateurs', APP: 'Avancement physique pondéré',
  CPROG: 'Coordonnateur des programmes', RPROG: 'Responsable de programme', RACTION: "Responsable d'action", RACTIVITE: "Responsable d'activité",
  // GAR : rédaction des documents
  NON_COMMENCEE: 'Non commencée', INTEGREE: 'Intégrée', TRANSMIS: 'Transmis', VERROUILLE: 'Verrouillé', ACTIVE: 'Active', RETIRE: 'Retiré', ACTIF_G: 'Actif',
  PAP: 'Projet annuel de performance', DPPD: 'Document de programmation pluriannuelle des dépenses', RECUEIL_PAP: 'Recueil des PAP',
  TEXTE: 'Texte', TABLEAU: 'Tableau', MIXTE: 'Texte et tableaux', PAR_ACTION: 'Une par action', PAR_PROGRAMME: 'Une par programme', UNIQUE: 'Unique',
  LIBRE: 'Libre', CORRECTION: 'Correction encadrée', FIGE: 'Figé', TRAITE: 'Traité',
  CG: 'Contrôleur de gestion', CEP: "Cellule d'études et de planification", RFIM_DAGE: 'RFIM / DAGE', DPB: 'DPB',
};

/** Libellé français d'un code. */
@Pipe({ name: 'libelle', standalone: true })
export class LibellePipe implements PipeTransform {
  transform(v: string | null | undefined): string { return v == null ? '' : (LIBELLES[v] ?? v); }
}

export const FORMATS = [PctPipe, IebPipe, MontantPipe, LibellePipe];
