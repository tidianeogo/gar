package sn.seap;

import org.junit.jupiter.api.Test;
import sn.seap.gouvernance.Comite;
import sn.seap.gouvernance.Regularite;
import sn.seap.gouvernance.Reunion;
import sn.seap.saisie.Piece;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/** Règles de régularité des comités, à dates fixes (sans base de données). */
class RegulariteTest {

    private static Comite comite(int frequence, LocalDate installation, String docs, int delai) {
        Comite c = new Comite();
        c.setFrequenceMois(frequence);
        c.setDateInstallation(installation);
        c.setDocumentsObligatoires(docs);
        c.setDelaiCrJours(delai);
        return c;
    }

    private static Reunion tenue(LocalDate d) {
        Reunion r = new Reunion();
        r.setId(UUID.randomUUID());
        r.setStatut("TENUE");
        r.setDatePrevue(d);
        r.setDateTenue(d);
        return r;
    }

    private static Piece piece(String categorie, LocalDate depot) {
        Piece p = new Piece();
        p.setCategorie(categorie);
        p.setDeposeLe(depot.atStartOfDay().atOffset(ZoneOffset.UTC));
        return p;
    }

    @Test
    void fenetresCaleesSurLeCalendrier() {
        List<Regularite.Fenetre> t = Regularite.fenetres(3, LocalDate.of(2026, 2, 10), LocalDate.of(2026, 12, 31));
        assertThat(t).hasSize(4);
        assertThat(t.get(0).debut()).isEqualTo(LocalDate.of(2026, 1, 1)); // la fenêtre d'installation compte
        assertThat(t.get(3).fin()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(Regularite.fenetres(6, LocalDate.of(2026, 7, 2), LocalDate.of(2026, 12, 31))).hasSize(1);
    }

    @Test
    void comiteMensuelAvecTrouEtDocumentManquant() {
        Comite c = comite(1, LocalDate.of(2026, 1, 1), "COMPTE_RENDU,LISTE_PRESENCE", 7);
        List<Reunion> rs = new ArrayList<>();
        Map<UUID, List<Piece>> ps = new HashMap<>();
        for (int m = 1; m <= 6; m++) {
            if (m == 3) continue;                       // pas de réunion en mars
            Reunion r = tenue(LocalDate.of(2026, m, 10));
            rs.add(r);
            List<Piece> l = new ArrayList<>();
            l.add(piece("COMPTE_RENDU", r.getDateTenue().plusDays(m == 5 ? 20 : 2)));   // mai : compte rendu hors délai
            l.add(piece("LISTE_PRESENCE", r.getDateTenue()));
            ps.put(r.getId(), l);
        }
        // fin du 2e trimestre, consultée bien après : 6 fenêtres échues, 4 satisfaites
        Regularite.Resultat res = Regularite.calculer(c, rs, ps, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 11, 1));
        assertThat(res.attendues()).isEqualTo(6);
        assertThat(res.conformes()).isEqualTo(4);
        assertThat(res.taux().doubleValue()).isCloseTo(66.67, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void fenetreEnCoursNonEchueNeComptePasSaufSiSatisfaite() {
        Comite c = comite(3, LocalDate.of(2026, 1, 1), "COMPTE_RENDU", 0);
        Reunion r1 = tenue(LocalDate.of(2026, 2, 15));
        Map<UUID, List<Piece>> ps = new HashMap<>(Map.of(r1.getId(), List.of(piece("COMPTE_RENDU", LocalDate.of(2026, 2, 16)))));
        // au 15 mai : T1 échu et satisfait, T2 en cours sans réunion → 1/1
        assertThat(Regularite.calculer(c, List.of(r1), ps, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 5, 15)))
                .isEqualTo(new Regularite.Resultat(1, 1));
        // réunion du T2 déjà tenue : la fenêtre en cours compte → 2/2
        Reunion r2 = tenue(LocalDate.of(2026, 5, 2));
        ps.put(r2.getId(), List.of(piece("COMPTE_RENDU", LocalDate.of(2026, 5, 3))));
        assertThat(Regularite.calculer(c, List.of(r1, r2), ps, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 5, 15)))
                .isEqualTo(new Regularite.Resultat(2, 2));
        // comité désactivé : rien n'est attendu
        c.setActif(false);
        assertThat(Regularite.calculer(c, List.of(r1, r2), ps, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 5, 15)).attendues()).isZero();
    }
}
