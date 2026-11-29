package sn.seap.saisie;

import java.util.EnumSet;
import java.util.Set;

/** Cycle de vie d'une déclaration (conception § 6.5). */
public enum StatutDeclaration {
    BROUILLON, SOUMISE, A_COMPLETER, VALIDEE_N1, VALIDEE, REJETEE, CONTESTEE, FIGEE, REMPLACEE;

    /** Statuts modifiables par l'agent. */
    public static final Set<StatutDeclaration> EDITABLES = EnumSet.of(BROUILLON, A_COMPLETER);
    /** Statuts pris en compte dans les consolidations. */
    public static final Set<StatutDeclaration> RETENUS = EnumSet.of(VALIDEE, FIGEE);
    /** Statuts qui comptent comme « saisie reçue » pour la complétude. */
    public static final Set<StatutDeclaration> RECUS = EnumSet.of(SOUMISE, VALIDEE_N1, VALIDEE, FIGEE, CONTESTEE);
}
