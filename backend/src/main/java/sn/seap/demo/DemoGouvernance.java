package sn.seap.demo;

import org.springframework.stereotype.Component;
import sn.seap.acces.Utilisateur;
import sn.seap.acces.UtilisateurRepository;
import sn.seap.gouvernance.*;
import sn.seap.livrables.Livrable;
import sn.seap.livrables.LivrableRepository;
import sn.seap.livrables.LivrableService;
import sn.seap.resultats.Noeud;
import sn.seap.resultats.NoeudRepository;
import sn.seap.saisie.PieceService;
import sn.seap.saisie.Validation;
import sn.seap.saisie.ValidationRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Jeu de démonstration v0.2 : comités, réunions et documents, livrables pondérés.
 * Ajouté aussi à une organisation « demo » créée par la v0.1 (sans réinitialiser la base).
 * Toutes les données sont fictives.
 */
@Component
public class DemoGouvernance {
    private final NoeudRepository noeuds;
    private final UtilisateurRepository utilisateurs;
    private final TypeComiteRepository types;
    private final ComiteRepository comites;
    private final ReunionRepository reunions;
    private final LivrableRepository livrables;
    private final ValidationRepository validations;
    private final PieceService pieces;

    private int an;
    private LocalDate auj;

    public DemoGouvernance(NoeudRepository noeuds, UtilisateurRepository utilisateurs, TypeComiteRepository types,
                           ComiteRepository comites, ReunionRepository reunions, LivrableRepository livrables,
                           ValidationRepository validations, PieceService pieces) {
        this.noeuds = noeuds; this.utilisateurs = utilisateurs; this.types = types; this.comites = comites;
        this.reunions = reunions; this.livrables = livrables; this.validations = validations; this.pieces = pieces;
    }

    public boolean present() { return !comites.findAll().isEmpty() || !livrables.findAll().isEmpty(); }

    /** À appeler dans une transaction, dans le contexte de l'organisation de démonstration. */
    public void peupler() {
        an = LocalDate.now().getYear();
        auj = LocalDate.now();
        Noeud p1 = n("1"), p2 = n("2"), a11 = n("1.1"), a12 = n("1.2"), x111 = n("1.1.1"), x121 = n("1.2.1"), x122 = n("1.2.2"), x141 = n("1.4.1");

        // ---------------------------------------------------------------- comités et réunions
        Comite cp1 = comite(p1, "PILOTAGE", "Comité de pilotage du programme 1", d(1, 15), "Aminata Diop, Directrice générale", "Direction du suivi-évaluation");
        tenue(cp1, d(6, 25), 5, Set.of());
        planifiee(cp1, d(12, 18));

        Comite cp2 = comite(p2, "PILOTAGE", "Comité de pilotage du programme 2", d(1, 15), "Aminata Diop, Directrice générale", "Direction générale");
        tenue(cp2, d(6, 30), 6, Set.of("RELEVE_DECISIONS"));      // relevé de décisions jamais déposé
        planifiee(cp2, d(12, 19));

        Comite cpr12 = comite(a12, "PROJET", "Comité projet « Infrastructures numériques »", d(1, 10), "Moussa Ndiaye, chef de programme", "Khady Fall");
        tenue(cpr12, d(3, 20), 4, Set.of());
        tenue(cpr12, d(6, 18), 3, Set.of());
        tenue(cpr12, d(9, 24), 36, Set.of());                    // compte rendu déposé hors délai (10 jours)
        planifiee(cpr12, d(12, 17));

        Comite cpr11 = comite(a11, "PROJET", "Comité projet « Connectivité »", d(1, 10), "Moussa Ndiaye, chef de programme", "Khady Fall");
        tenue(cpr11, d(3, 25), 5, Set.of());
        statut(cpr11, d(6, 20), "REPORTEE", "Report faute de quorum");
        tenue(cpr11, d(9, 26), 2, Set.of());
        planifiee(cpr11, d(12, 16));

        Comite ct121 = comite(x121, "TECHNIQUE", "Comité technique du déploiement de l'intranet", d(2, 1), "Ibrahima Sow, chef du service réseaux", "Mariama Ba");
        for (int m = 2; m <= 11; m++) {
            if (m == 6) continue;                                   // aucune réunion en juin
            tenue(ct121, d(m, 10), 3, m == 10 ? Set.of("LISTE_PRESENCE") : Set.of());
        }
        planifiee(ct121, d(12, 10));

        Comite ct122 = comite(x122, "TECHNIQUE", "Comité technique du centre de données", d(4, 1), "Ibrahima Sow, chef du service réseaux", "Mariama Ba");
        for (int m : new int[]{4, 5, 6, 9}) tenue(ct122, d(m, 12), 2, Set.of());
        statut(ct122, d(7, 12), "ANNULEE", "Annulée : fournisseur indisponible");
        statut(ct122, d(8, 12), "ANNULEE", "Annulée : congés");
        planifiee(ct122, d(11, 12));                                // non tenue à ce jour : en retard
        planifiee(ct122, d(12, 12));

        // ---------------------------------------------------------------- livrables
        // 1.2.1 : 55 % validés → 275 M payables sur 500 M (260 M déjà payés à fin T3)
        livrable(x121, "L1", "Étude de faisabilité et avant-projet détaillé", "ETUDE", 10, d(3, 31), Livrable.VALIDE, d(3, 25), "resp.activite", "resp.action");
        livrable(x121, "L2", "Plan de déploiement des 12 sites approuvé", "RAPPORT", 10, d(6, 30), Livrable.VALIDE, d(6, 20), "resp.activite", "resp.action");
        livrable(x121, "L3", "PV de réception du lot 1 (sites 1 à 4)", "OUVRAGE", 35, d(9, 30), Livrable.VALIDE, d(10, 5), "resp.activite", "resp.action");
        livrable(x121, "L4", "PV de réception du lot 2 (sites 5 à 8)", "OUVRAGE", 30, d(12, 15), Livrable.SOUMIS, d(11, 20), "resp.activite", null);
        livrable(x121, "L5", "PV de réception du lot 3 et rapport final", "OUVRAGE", 15, LocalDate.of(an + 1, 6, 30), Livrable.PREVU, null, null, null);
        // 1.2.2
        livrable(x122, "L1", "Étude de site et avant-projet sommaire", "ETUDE", 20, d(4, 30), Livrable.VALIDE, d(4, 28), "resp.activite", "resp.action");
        livrable(x122, "L2", "Dossier d'appel d'offres", "RAPPORT", 20, d(7, 31), Livrable.VALIDE, d(8, 6), "resp.activite", "resp.action");
        livrable(x122, "L3", "Réception du génie civil de la salle", "OUVRAGE", 40, LocalDate.of(an + 1, 3, 31), Livrable.PREVU, null, null, null);
        livrable(x122, "L4", "Mise en service et transfert d'exploitation", "OUVRAGE", 20, LocalDate.of(an + 1, 9, 30), Livrable.PREVU, null, null, null);
        // 1.1.1 : le tronçon 1 attend sa validation
        livrable(x111, "L1", "Avant-projet détaillé du réseau régional", "ETUDE", 20, d(5, 31), Livrable.VALIDE, d(5, 30), "resp.activite", "resp.action");
        livrable(x111, "L2", "PV de réception du tronçon 1", "OUVRAGE", 40, d(10, 31), Livrable.SOUMIS, d(10, 28), "resp.activite", null);
        livrable(x111, "L3", "PV de réception du tronçon 2", "OUVRAGE", 40, LocalDate.of(an + 1, 6, 30), Livrable.PREVU, null, null, null);
        // 1.4.1 : plan de formation en retard → paiements plafonnés à zéro
        livrable(x141, "L1", "Plan de formation validé", "RAPPORT", 30, d(5, 31), Livrable.PREVU, null, null, null);
        livrable(x141, "L2", "Rapport de la première session", "FORMATION", 70, d(12, 31), Livrable.PREVU, null, null, null);
        // Niveaux supérieurs
        livrable(a12, "L1", "Schéma directeur des infrastructures numériques", "ETUDE", 100, d(6, 30), Livrable.VALIDE, d(6, 26), "resp.action", "chef.programme");
        livrable(p1, "L1", "Rapport semestriel de performance (S1)", "RAPPORT", 50, d(7, 31), Livrable.VALIDE, d(7, 29), "chef.programme", "decideur");
        livrable(p1, "L2", "Rapport annuel de performance", "RAPPORT", 50, LocalDate.of(an + 1, 2, 28), Livrable.PREVU, null, null, null);
        // Programme 2 : la stratégie est échue et non validée → paiements suspendus sur tout le programme
        livrable(p2, "L1", "Stratégie nationale des données adoptée", "RAPPORT", 100, d(9, 30), Livrable.PREVU, null, null, null);
    }

    // ================================================================ aides

    private Noeud n(String code) { return noeuds.findByCode(code).orElseThrow(() -> new IllegalStateException("nœud " + code)); }
    private LocalDate d(int mois, int jour) { return LocalDate.of(an, mois, jour); }
    private Utilisateur u(String id) { return id == null ? null : utilisateurs.findByIdentifiantIgnoreCase(id).orElse(null); }
    private static OffsetDateTime instant(LocalDate d) { return d.atTime(LocalTime.of(10, 0)).atOffset(ZoneOffset.UTC); }

    private Comite comite(Noeud n, String type, String libelle, LocalDate installation, String president, String secretariat) {
        TypeComite t = types.findByCode(type).orElseThrow();
        Comite c = new Comite();
        c.setNoeudId(n.getId());
        c.setTypeComiteId(t.getId());
        c.setLibelle(libelle);
        c.setFrequenceMois(t.getFrequenceMois());
        c.setDocumentsObligatoires(t.getDocumentsObligatoires());
        c.setDelaiCrJours(t.getDelaiCrJours());
        c.setPresident(president);
        c.setSecretariat(secretariat);
        c.setMembres("Représentants des directions concernées, partenaire technique et financier");
        c.setDateInstallation(installation);
        c.setCreePar("demo");
        return comites.save(c);
    }

    /** Réunion tenue ; ses documents obligatoires sont déposés {@code delai} jours après, sauf ceux de {@code manquants}. */
    private void tenue(Comite c, LocalDate date, int delai, Set<String> manquants) {
        if (date.isAfter(auj)) { planifiee(c, date); return; }
        Reunion r = reunion(c, date, "TENUE");
        r.setDateTenue(date);
        r.setNbParticipants(8 + date.getMonthValue() % 5);
        r.setOrdreDuJour("1. Point d'avancement physique et financier\n2. Difficultés et risques\n3. Décisions et recommandations");
        r.setDecisions("Recommandations adoptées ; prochaine revue à la réunion suivante.");
        reunions.save(r);
        LocalDate depot = date.plusDays(delai);
        if (depot.isAfter(auj)) depot = auj;
        for (String doc : c.documents()) {
            if (manquants.contains(doc)) continue;
            String nom = doc.toLowerCase().replace('_', '-') + "-" + date + ".txt";
            String texte = GouvernanceService.DOCUMENTS.getOrDefault(doc, doc) + " — " + c.getLibelle() + " — réunion du " + date
                    + "\n\nDocument fictif du jeu de démonstration SEAP.\n";
            pieces.deposerSysteme(GouvernanceService.REUNION, r.getId(), doc, nom, texte.getBytes(StandardCharsets.UTF_8), instant(depot), null);
        }
    }

    private void planifiee(Comite c, LocalDate date) {
        Reunion r = reunion(c, date, "PLANIFIEE");
        r.setOrdreDuJour("Revue trimestrielle des résultats");
        reunions.save(r);
    }

    private void statut(Comite c, LocalDate date, String statut, String commentaire) {
        Reunion r = reunion(c, date, statut);
        r.setDecisions(commentaire);
        reunions.save(r);
    }

    private Reunion reunion(Comite c, LocalDate date, String statut) {
        Reunion r = new Reunion();
        r.setComiteId(c.getId());
        r.setDatePrevue(date);
        r.setStatut(statut);
        r.setLieu("Salle de conférence, siège");
        r.setSaisiPar("demo");
        return r;
    }

    private void livrable(Noeud n, String code, String libelle, String type, double poids, LocalDate echeance, String statut,
                          LocalDate date, String soumisPar, String validePar) {
        Livrable l = new Livrable();
        l.setNoeudId(n.getId());
        l.setCode(code);
        l.setLibelle(libelle);
        l.setTypeLivrable(type);
        l.setPoids(BigDecimal.valueOf(poids));
        l.setEcheance(echeance);
        l.setCreePar("demo");
        // Si la date fictive est encore à venir, le livrable reste prévu.
        if (date != null && date.isAfter(auj)) statut = Livrable.PREVU;
        l.setStatut(statut);
        if (!Livrable.PREVU.equals(statut)) {
            Utilisateur s = u(soumisPar);
            l.setSoumisPar(s == null ? null : s.getId());
            l.setSoumisLe(instant(Livrable.VALIDE.equals(statut) ? date.minusDays(3) : date));
        }
        Utilisateur v = u(validePar);
        if (Livrable.VALIDE.equals(statut) && v != null) {
            l.setValidePar(v.getId());
            l.setValideLe(instant(date));
        }
        l = livrables.save(l);
        if (!Livrable.PREVU.equals(statut)) {
            String nom = (code + "-" + libelle).toLowerCase().replaceAll("[^a-z0-9]+", "-") + ".txt";
            pieces.deposerSysteme(LivrableService.LIVRABLE, l.getId(), "LIVRABLE", nom,
                    (libelle + "\n\nDocument fictif du jeu de démonstration SEAP.\n").getBytes(StandardCharsets.UTF_8),
                    l.getSoumisLe(), l.getSoumisPar());
        }
        if (Livrable.VALIDE.equals(statut) && v != null) {
            Validation x = new Validation();
            x.setObjetType(LivrableService.LIVRABLE);
            x.setObjetId(l.getId());
            x.setEtape(1);
            x.setValidateurId(v.getId());
            x.setDecision("VALIDE");
            x.setHorodatage(instant(date));
            validations.save(x);
        }
    }
}
