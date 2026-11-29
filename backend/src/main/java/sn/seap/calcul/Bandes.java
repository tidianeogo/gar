package sn.seap.calcul;

import sn.seap.parametrage.ParametreService.SeuilsIeb;

import java.math.BigDecimal;

/** Classement de l'IEB dans les bandes paramétrées. */
public final class Bandes {
    public static final String A_VERIFIER = "A_VERIFIER";
    public static final String ALIGNE = "ALIGNE";
    public static final String VIGILANCE = "VIGILANCE";
    public static final String CRITIQUE = "CRITIQUE";
    public static final String NON_APPLICABLE = "NON_APPLICABLE";

    private Bandes() {}

    public static String classer(BigDecimal ieb, SeuilsIeb s) {
        if (ieb == null) return NON_APPLICABLE;
        if (ieb.compareTo(s.haut()) > 0) return A_VERIFIER;
        if (ieb.compareTo(s.aligne()) >= 0) return ALIGNE;
        if (ieb.compareTo(s.vigilance()) >= 0) return VIGILANCE;
        return CRITIQUE;
    }

    public static boolean enAlerte(String bande) {
        return CRITIQUE.equals(bande) || VIGILANCE.equals(bande);
    }
}
