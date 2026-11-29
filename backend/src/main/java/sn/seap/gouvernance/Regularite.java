package sn.seap.gouvernance;

import sn.seap.saisie.Piece;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * Règles de régularité des comités (conception v0.2, § 10.3), sans accès à la base : testables isolément.
 * <ul>
 *   <li>L'exercice est découpé en fenêtres calées sur le calendrier, de la fréquence du comité
 *       (1 mois, 3 mois = trimestres, 6 mois = semestres, 12 mois = année).</li>
 *   <li>Une fenêtre est attendue dès qu'elle est échue à la date de référence (fin de période, ou aujourd'hui
 *       pour la période en cours), ou plus tôt si elle est déjà satisfaite. La fenêtre d'installation compte.</li>
 *   <li>Une fenêtre est satisfaite par une réunion conforme : tenue, avec tous les documents obligatoires
 *       déposés, dans le délai fixé après la tenue.</li>
 *   <li>Taux = fenêtres satisfaites / fenêtres attendues. Aux niveaux supérieurs on additionne numérateurs
 *       et dénominateurs (jamais de moyenne de taux).</li>
 * </ul>
 */
public final class Regularite {
    private Regularite() {}

    public record Fenetre(LocalDate debut, LocalDate fin) {
        boolean contient(LocalDate d) { return d != null && !d.isBefore(debut) && !d.isAfter(fin); }
    }

    public record Resultat(int attendues, int conformes) {
        public static final Resultat VIDE = new Resultat(0, 0);
        public Resultat plus(Resultat o) { return new Resultat(attendues + o.attendues, conformes + o.conformes); }
        public BigDecimal taux() {
            return attendues == 0 ? null : BigDecimal.valueOf(conformes).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(attendues), MathContext.DECIMAL64).setScale(4, RoundingMode.HALF_UP);
        }
    }

    /** Fenêtres de l'exercice de {@code finPeriode} qui commencent au plus tard à cette date. */
    public static List<Fenetre> fenetres(int frequenceMois, LocalDate installation, LocalDate finPeriode) {
        int f = Math.max(1, Math.min(12, frequenceMois));
        List<Fenetre> res = new ArrayList<>();
        LocalDate debut = LocalDate.of(finPeriode.getYear(), 1, 1);
        while (!debut.isAfter(finPeriode)) {
            Fenetre w = new Fenetre(debut, debut.plusMonths(f).minusDays(1));
            if (installation == null || !w.fin().isBefore(installation)) res.add(w);
            debut = debut.plusMonths(f);
        }
        return res;
    }

    /** Documents obligatoires absents ou déposés hors délai pour une réunion tenue. */
    public static List<String> documentsManquants(Comite c, Reunion r, List<Piece> pieces) {
        List<String> manquants = new ArrayList<>();
        for (String doc : c.documents()) {
            boolean ok = pieces.stream().anyMatch(p -> doc.equals(p.getCategorie()) && dansDelai(c, r, p));
            if (!ok) manquants.add(doc);
        }
        return manquants;
    }

    private static boolean dansDelai(Comite c, Reunion r, Piece p) {
        if (c.getDelaiCrJours() <= 0 || r.getDateTenue() == null || p.getDeposeLe() == null) return true;
        return !p.getDeposeLe().toLocalDate().isAfter(r.getDateTenue().plusDays(c.getDelaiCrJours()));
    }

    public static boolean conforme(Comite c, Reunion r, List<Piece> pieces) {
        return "TENUE".equals(r.getStatut()) && r.getDateTenue() != null && documentsManquants(c, r, pieces).isEmpty();
    }

    /** Régularité d'un comité à la fin d'une période ({@code aujourdhui} borne la période en cours). */
    public static Resultat calculer(Comite c, List<Reunion> reunions, Map<UUID, List<Piece>> pieces,
                                    LocalDate finPeriode, LocalDate aujourdhui) {
        if (!c.isActif()) return Resultat.VIDE;
        LocalDate ref = finPeriode.isBefore(aujourdhui) ? finPeriode : aujourdhui;
        List<LocalDate> tenues = reunions.stream()
                .filter(r -> r.getDateTenue() != null && !r.getDateTenue().isAfter(finPeriode))
                .filter(r -> conforme(c, r, pieces.getOrDefault(r.getId(), List.of())))
                .map(Reunion::getDateTenue).toList();
        int att = 0, conf = 0;
        for (Fenetre w : fenetres(c.getFrequenceMois(), c.getDateInstallation(), finPeriode)) {
            boolean satisfaite = tenues.stream().anyMatch(w::contient);
            boolean echue = !w.fin().isAfter(ref);
            if (echue || (satisfaite && !w.debut().isAfter(ref))) {
                att++;
                if (satisfaite) conf++;
            }
        }
        return new Resultat(att, conf);
    }
}
