package sn.seap.gouvernance;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.acces.PerimetreService;
import sn.seap.acces.RoleMetier.Permission;
import sn.seap.calcul.CalculDemande;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;
import sn.seap.parametrage.*;
import sn.seap.resultats.*;
import sn.seap.saisie.Piece;
import sn.seap.saisie.PieceRepository;
import sn.seap.saisie.PieceService;
import sn.seap.saisie.SaisieVues.PieceVue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Gouvernance : comités rattachés aux nœuds (pilotage au niveau programme, projet au niveau action,
 * technique au niveau activité, selon les types paramétrés), réunions, documents obligatoires et
 * indicateur de régularité (conception v0.2, § 10).
 */
@Service
public class GouvernanceService {
    public static final String REUNION = "REUNION";
    public static final Map<String, String> DOCUMENTS = new LinkedHashMap<>();
    static {
        DOCUMENTS.put("CONVOCATION", "Convocation");
        DOCUMENTS.put("ORDRE_DU_JOUR", "Ordre du jour");
        DOCUMENTS.put("LISTE_PRESENCE", "Liste de présence");
        DOCUMENTS.put("COMPTE_RENDU", "Compte rendu");
        DOCUMENTS.put("RELEVE_DECISIONS", "Relevé de décisions");
        DOCUMENTS.put("RAPPORT_AVANCEMENT", "Rapport d'avancement");
        DOCUMENTS.put("PRESENTATION", "Support de présentation");
        DOCUMENTS.put("AUTRE", "Autre document");
    }
    private static final List<String> STATUTS = List.of("PLANIFIEE", "TENUE", "REPORTEE", "ANNULEE");

    private final TypeComiteRepository types;
    private final ComiteRepository comites;
    private final ReunionRepository reunions;
    private final PieceRepository pieces;
    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;
    private final PeriodeRepository periodeRepo;
    private final NoeudService noeudService;
    private final PerimetreService perimetre;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final ApplicationEventPublisher events;

    public GouvernanceService(TypeComiteRepository types, ComiteRepository comites, ReunionRepository reunions,
                              PieceRepository pieces, NoeudRepository noeuds, NiveauRepository niveaux,
                              PeriodeRepository periodeRepo, NoeudService noeudService, PerimetreService perimetre,
                              AuditService audit, UtilisateurCourant courant, ApplicationEventPublisher events) {
        this.types = types; this.comites = comites; this.reunions = reunions; this.pieces = pieces; this.noeuds = noeuds;
        this.niveaux = niveaux; this.periodeRepo = periodeRepo; this.noeudService = noeudService; this.perimetre = perimetre;
        this.audit = audit; this.courant = courant; this.events = events;
    }

    // ================================================================ vues

    public record TypeComiteVue(UUID id, String code, String libelle, int niveauRang, String niveau, int frequenceMois,
                                List<String> documentsObligatoires, int delaiCrJours, boolean actif) {}

    public record Referentiel(List<TypeComiteVue> types, Map<String, String> documents) {}

    public record ReunionVue(UUID id, LocalDate datePrevue, LocalDate dateTenue, String statut, String lieu, String ordreDuJour,
                             String decisions, Integer nbParticipants, boolean conforme, boolean enRetard,
                             List<String> documentsManquants, List<PieceVue> pieces) {}

    public record ComiteVue(UUID id, UUID noeudId, String noeud, String type, String typeLibelle, String libelle,
                            int frequenceMois, List<String> documentsObligatoires, int delaiCrJours, String president,
                            String secretariat, String membres, LocalDate dateInstallation, boolean actif,
                            int reunionsAttendues, int reunionsConformes, BigDecimal tauxRegularite,
                            LocalDate prochaineReunion, List<ReunionVue> reunions, boolean peutGerer) {}

    public record ComitesNoeud(UUID noeudId, int niveauRang, List<TypeComiteVue> typesPossibles, List<ComiteVue> comites,
                               boolean peutGerer) {}

    @Transactional(readOnly = true)
    public Referentiel referentiel() {
        return new Referentiel(types.findAllByOrderByNiveauRangAscCodeAsc().stream().map(this::vueType).toList(), DOCUMENTS);
    }

    TypeComiteVue vueType(TypeComite t) {
        String niv = niveaux.findByRang(t.getNiveauRang()).map(Niveau::getLibelle).orElse("niveau " + t.getNiveauRang());
        return new TypeComiteVue(t.getId(), t.getCode(), t.getLibelle(), t.getNiveauRang(), niv, t.getFrequenceMois(),
                decouper(t.getDocumentsObligatoires()), t.getDelaiCrJours(), t.isActif());
    }

    @Transactional(readOnly = true)
    public ComitesNoeud comites(UUID noeudId, UUID periodeId) {
        Noeud n = noeudService.charger(noeudId);
        perimetre.exiger(n, Permission.LIRE);
        Periode p = periodeRepo.findById(noeudService.periodeOuCourante(periodeId)).orElseThrow();
        int rang = niveaux.findById(n.getNiveauId()).map(Niveau::getRang).orElse(0);
        boolean gerer = perimetre.peut(n, Permission.PLANIFIER);
        List<TypeComiteVue> possibles = types.findAllByOrderByNiveauRangAscCodeAsc().stream()
                .filter(t -> t.isActif() && t.getNiveauRang() == rang).map(this::vueType).toList();
        return new ComitesNoeud(n.getId(), rang, possibles, vues(comites.findByNoeudIdOrderByLibelleAsc(noeudId), Map.of(n.getId(), n), p, true), gerer);
    }

    /** Comités du périmètre de l'utilisateur avec leur régularité, les moins réguliers d'abord. */
    @Transactional(readOnly = true)
    public List<ComiteVue> suivi(UUID periodeId) {
        Periode p = periodeRepo.findById(noeudService.periodeOuCourante(periodeId)).orElseThrow();
        Map<UUID, Noeud> visibles = new LinkedHashMap<>();
        for (Vues.NoeudVue r : noeudService.racines(p.getId())) {
            Noeud rn = noeudService.charger(r.id());
            if (!perimetre.peut(rn, Permission.LIRE)) continue;
            noeuds.findByCheminStartingWithOrderByCheminAsc(rn.getChemin()).forEach(x -> visibles.put(x.getId(), x));
        }
        if (visibles.isEmpty()) return List.of();
        List<ComiteVue> res = new ArrayList<>(vues(comites.findByNoeudIdIn(visibles.keySet()), visibles, p, false));
        res.sort(Comparator.comparing((ComiteVue c) -> c.tauxRegularite() == null ? BigDecimal.valueOf(1000) : c.tauxRegularite())
                .thenComparing(ComiteVue::noeud));
        return res;
    }

    private List<ComiteVue> vues(List<Comite> cs, Map<UUID, Noeud> noeudsParId, Periode p, boolean detail) {
        if (cs.isEmpty()) return List.of();
        Map<UUID, TypeComite> ts = types.findAll().stream().collect(Collectors.toMap(TypeComite::getId, t -> t));
        Map<UUID, List<Reunion>> rs = reunions.findByComiteIdIn(cs.stream().map(Comite::getId).toList()).stream()
                .collect(Collectors.groupingBy(Reunion::getComiteId));
        Map<UUID, List<Piece>> ps = piecesDe(rs.values().stream().flatMap(List::stream).map(Reunion::getId).toList());
        LocalDate auj = LocalDate.now();
        List<ComiteVue> res = new ArrayList<>();
        for (Comite c : cs) {
            Noeud n = noeudsParId.get(c.getNoeudId());
            TypeComite t = ts.get(c.getTypeComiteId());
            List<Reunion> lr = new ArrayList<>(rs.getOrDefault(c.getId(), List.of()));
            lr.sort(Comparator.comparing(Reunion::getDatePrevue).reversed());
            Regularite.Resultat reg = Regularite.calculer(c, lr, ps, p.getFin(), auj);
            LocalDate prochaine = lr.stream().filter(r -> "PLANIFIEE".equals(r.getStatut()) && !r.getDatePrevue().isBefore(auj))
                    .map(Reunion::getDatePrevue).min(Comparator.naturalOrder()).orElse(null);
            List<ReunionVue> rv = (detail ? lr : lr.stream().limit(3).toList()).stream().map(r -> vueReunion(c, r, ps.getOrDefault(r.getId(), List.of()), auj)).toList();
            boolean gerer = n != null && perimetre.peut(n, Permission.PLANIFIER);
            res.add(new ComiteVue(c.getId(), c.getNoeudId(), n == null ? "?" : n.getCode() + " · " + n.getLibelle(),
                    t == null ? null : t.getCode(), t == null ? null : t.getLibelle(), c.getLibelle(), c.getFrequenceMois(),
                    c.documents(), c.getDelaiCrJours(), c.getPresident(), c.getSecretariat(), c.getMembres(), c.getDateInstallation(),
                    c.isActif(), reg.attendues(), reg.conformes(), reg.taux(), prochaine, rv, gerer));
        }
        return res;
    }

    private ReunionVue vueReunion(Comite c, Reunion r, List<Piece> ps, LocalDate auj) {
        boolean tenue = "TENUE".equals(r.getStatut());
        return new ReunionVue(r.getId(), r.getDatePrevue(), r.getDateTenue(), r.getStatut(), r.getLieu(), r.getOrdreDuJour(),
                r.getDecisions(), r.getNbParticipants(), Regularite.conforme(c, r, ps),
                "PLANIFIEE".equals(r.getStatut()) && r.getDatePrevue().isBefore(auj),
                tenue ? Regularite.documentsManquants(c, r, ps) : c.documents(),
                ps.stream().map(PieceService::vue).toList());
    }

    private Map<UUID, List<Piece>> piecesDe(Collection<UUID> reunionIds) {
        if (reunionIds.isEmpty()) return Map.of();
        return pieces.findByObjetIdIn(reunionIds).stream().collect(Collectors.groupingBy(Piece::getObjetId));
    }

    // ================================================================ calcul (moteur de consolidation)

    /** Régularité des comités propres d'un nœud à la fin d'une période. */
    @Transactional(readOnly = true)
    public Regularite.Resultat regularite(UUID noeudId, Periode p) {
        List<Comite> cs = comites.findByNoeudIdOrderByLibelleAsc(noeudId);
        if (cs.isEmpty()) return Regularite.Resultat.VIDE;
        Map<UUID, List<Reunion>> rs = reunions.findByComiteIdIn(cs.stream().map(Comite::getId).toList()).stream()
                .collect(Collectors.groupingBy(Reunion::getComiteId));
        Map<UUID, List<Piece>> ps = piecesDe(rs.values().stream().flatMap(List::stream).map(Reunion::getId).toList());
        Regularite.Resultat total = Regularite.Resultat.VIDE;
        for (Comite c : cs) total = total.plus(Regularite.calculer(c, rs.getOrDefault(c.getId(), List.of()), ps, p.getFin(), LocalDate.now()));
        return total;
    }

    // ================================================================ écriture

    public record ComiteForm(String typeCode, String libelle, Integer frequenceMois, List<String> documentsObligatoires,
                             Integer delaiCrJours, String president, String secretariat, String membres,
                             LocalDate dateInstallation, Boolean actif) {}

    @Transactional
    public Comite creerComite(UUID noeudId, ComiteForm f) {
        Noeud n = noeudService.charger(noeudId);
        perimetre.exiger(n, Permission.PLANIFIER);
        TypeComite t = types.findByCode(f.typeCode() == null ? "" : f.typeCode())
                .orElseThrow(() -> ApiException.invalide("Type de comité inconnu"));
        int rang = niveaux.findById(n.getNiveauId()).map(Niveau::getRang).orElse(0);
        if (t.getNiveauRang() != rang) {
            String attendu = niveaux.findByRang(t.getNiveauRang()).map(Niveau::getLibelle).orElse("rang " + t.getNiveauRang());
            throw ApiException.invalide("Un « " + t.getLibelle() + " » se rattache au niveau « " + attendu + " »");
        }
        Comite c = new Comite();
        c.setNoeudId(n.getId());
        c.setTypeComiteId(t.getId());
        c.setLibelle(f.libelle() == null || f.libelle().isBlank() ? t.getLibelle() + " " + n.getCode() : f.libelle().trim());
        c.setFrequenceMois(t.getFrequenceMois());
        c.setDocumentsObligatoires(t.getDocumentsObligatoires());
        c.setDelaiCrJours(t.getDelaiCrJours());
        c.setDateInstallation(LocalDate.now());
        c.setCreePar(courant.identifiant());
        appliquer(c, f);
        comites.save(c);
        audit.tracer("COMITE_CREE", "COMITE", c.getId(), n.getCode() + " « " + c.getLibelle() + " » tous les " + c.getFrequenceMois() + " mois");
        recalculer(n.getId(), null);
        return c;
    }

    @Transactional
    public Comite modifierComite(UUID id, ComiteForm f) {
        Comite c = comite(id);
        Noeud n = noeudService.charger(c.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        appliquer(c, f);
        comites.save(c);
        audit.tracer("COMITE_MODIFIE", "COMITE", id, n.getCode() + " « " + c.getLibelle() + " » fréquence " + c.getFrequenceMois()
                + " mois ; documents " + c.getDocumentsObligatoires() + (c.isActif() ? "" : " ; désactivé"));
        recalculer(n.getId(), null);
        return c;
    }

    private void appliquer(Comite c, ComiteForm f) {
        if (f.libelle() != null && !f.libelle().isBlank()) c.setLibelle(f.libelle().trim());
        if (f.frequenceMois() != null) {
            if (f.frequenceMois() < 1 || f.frequenceMois() > 12) throw ApiException.invalide("La fréquence doit être comprise entre 1 et 12 mois");
            c.setFrequenceMois(f.frequenceMois());
        }
        if (f.documentsObligatoires() != null) c.setDocumentsObligatoires(joindre(f.documentsObligatoires()));
        if (f.delaiCrJours() != null) {
            if (f.delaiCrJours() < 0) throw ApiException.invalide("Délai négatif");
            c.setDelaiCrJours(f.delaiCrJours());
        }
        if (f.president() != null) c.setPresident(f.president());
        if (f.secretariat() != null) c.setSecretariat(f.secretariat());
        if (f.membres() != null) c.setMembres(f.membres());
        if (f.dateInstallation() != null) c.setDateInstallation(f.dateInstallation());
        if (f.actif() != null) c.setActif(f.actif());
    }

    public record ReunionForm(LocalDate datePrevue, LocalDate dateTenue, String statut, String lieu, String ordreDuJour,
                              String decisions, Integer nbParticipants) {}

    @Transactional
    public Reunion planifierReunion(UUID comiteId, ReunionForm f) {
        Comite c = comite(comiteId);
        Noeud n = noeudService.charger(c.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (f.datePrevue() == null) throw ApiException.invalide("Date prévue requise");
        Reunion r = new Reunion();
        r.setComiteId(c.getId());
        r.setDatePrevue(f.datePrevue());
        r.setSaisiPar(courant.identifiant());
        appliquer(r, f);
        reunions.save(r);
        audit.tracer("REUNION_PLANIFIEE", REUNION, r.getId(), c.getLibelle() + " le " + r.getDatePrevue());
        if ("TENUE".equals(r.getStatut())) recalculer(n.getId(), r.getDateTenue());
        return r;
    }

    @Transactional
    public Reunion modifierReunion(UUID id, ReunionForm f) {
        Reunion r = reunion(id);
        Comite c = comite(r.getComiteId());
        Noeud n = noeudService.charger(c.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        String avant = r.getStatut();
        if (f.datePrevue() != null) r.setDatePrevue(f.datePrevue());
        appliquer(r, f);
        reunions.save(r);
        audit.tracer("REUNION_" + r.getStatut(), REUNION, id, c.getLibelle() + " prévue le " + r.getDatePrevue()
                + (r.getDateTenue() == null ? "" : ", tenue le " + r.getDateTenue()) + (avant.equals(r.getStatut()) ? "" : " (" + avant + " → " + r.getStatut() + ")"));
        recalculer(n.getId(), r.getDateTenue() != null ? r.getDateTenue() : r.getDatePrevue());
        return r;
    }

    private void appliquer(Reunion r, ReunionForm f) {
        if (f.statut() != null) {
            if (!STATUTS.contains(f.statut())) throw ApiException.invalide("Statut de réunion inconnu");
            r.setStatut(f.statut());
        }
        if (f.lieu() != null) r.setLieu(f.lieu());
        if (f.ordreDuJour() != null) r.setOrdreDuJour(f.ordreDuJour());
        if (f.decisions() != null) r.setDecisions(f.decisions());
        if (f.nbParticipants() != null) r.setNbParticipants(f.nbParticipants());
        if ("TENUE".equals(r.getStatut())) {
            LocalDate d = f.dateTenue() != null ? f.dateTenue() : (r.getDateTenue() != null ? r.getDateTenue() : r.getDatePrevue());
            if (d.isAfter(LocalDate.now())) throw ApiException.invalide("Une réunion ne peut pas être déclarée tenue à une date future");
            r.setDateTenue(d);
        } else {
            r.setDateTenue(null);
        }
    }

    @Transactional
    public void supprimerReunion(UUID id) {
        Reunion r = reunion(id);
        Comite c = comite(r.getComiteId());
        Noeud n = noeudService.charger(c.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (!"PLANIFIEE".equals(r.getStatut()) || pieces.countByObjetId(id) > 0)
            throw ApiException.conflit("Seule une réunion planifiée sans document peut être supprimée : déclarez-la plutôt reportée ou annulée");
        reunions.delete(r);
        audit.tracer("REUNION_SUPPRIMEE", REUNION, id, c.getLibelle() + " du " + r.getDatePrevue());
    }

    /** Planifie une réunion par fenêtre restante de l'exercice (le 15 du dernier mois de chaque fenêtre). */
    @Transactional
    public int genererCalendrier(UUID comiteId) {
        Comite c = comite(comiteId);
        Noeud n = noeudService.charger(c.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        LocalDate auj = LocalDate.now();
        List<Reunion> existantes = reunions.findByComiteIdOrderByDatePrevueDesc(c.getId());
        int nb = 0;
        for (Regularite.Fenetre w : Regularite.fenetres(c.getFrequenceMois(), c.getDateInstallation(), LocalDate.of(auj.getYear(), 12, 31))) {
            if (w.fin().isBefore(auj)) continue;
            boolean couverte = existantes.stream().anyMatch(r -> !"ANNULEE".equals(r.getStatut()) && !"REPORTEE".equals(r.getStatut())
                    && w.contient(r.getDateTenue() != null ? r.getDateTenue() : r.getDatePrevue()));
            if (couverte) continue;
            LocalDate d = w.fin().withDayOfMonth(Math.min(15, w.fin().lengthOfMonth()));
            if (d.isBefore(auj)) d = w.fin();
            Reunion r = new Reunion();
            r.setComiteId(c.getId());
            r.setDatePrevue(d);
            r.setSaisiPar(courant.identifiant());
            reunions.save(r);
            nb++;
        }
        audit.tracer("CALENDRIER_GENERE", "COMITE", c.getId(), nb + " réunion(s) planifiée(s)");
        return nb;
    }

    // ================================================================ types de comités (paramétrage)

    public record TypeComiteForm(String code, String libelle, Integer niveauRang, Integer frequenceMois,
                                 List<String> documentsObligatoires, Integer delaiCrJours, Boolean actif) {}

    @Transactional
    public TypeComiteVue enregistrerType(UUID id, TypeComiteForm f) {
        TypeComite t;
        if (id == null) {
            if (f.code() == null || f.code().isBlank()) throw ApiException.invalide("Code requis");
            String code = f.code().trim().toUpperCase();
            if (types.existsByCode(code)) throw ApiException.conflit("Le code " + code + " existe déjà");
            t = new TypeComite();
            t.setCode(code);
        } else t = types.findById(id).orElseThrow(() -> ApiException.introuvable("Type de comité"));
        if (f.libelle() != null && !f.libelle().isBlank()) t.setLibelle(f.libelle().trim());
        if (t.getLibelle() == null) throw ApiException.invalide("Libellé requis");
        if (f.niveauRang() != null) {
            if (niveaux.findByRang(f.niveauRang()).isEmpty()) throw ApiException.invalide("Aucun niveau de rang " + f.niveauRang());
            t.setNiveauRang(f.niveauRang());
        }
        if (t.getNiveauRang() == 0) throw ApiException.invalide("Niveau de rattachement requis");
        if (f.frequenceMois() != null) {
            if (f.frequenceMois() < 1 || f.frequenceMois() > 12) throw ApiException.invalide("La fréquence doit être comprise entre 1 et 12 mois");
            t.setFrequenceMois(f.frequenceMois());
        }
        if (t.getFrequenceMois() == 0) throw ApiException.invalide("Fréquence requise");
        if (f.documentsObligatoires() != null) t.setDocumentsObligatoires(joindre(f.documentsObligatoires()));
        if (f.delaiCrJours() != null) t.setDelaiCrJours(Math.max(0, f.delaiCrJours()));
        if (f.actif() != null) t.setActif(f.actif());
        types.save(t);
        audit.tracer(id == null ? "TYPE_COMITE_CREE" : "TYPE_COMITE_MODIFIE", "TYPE_COMITE", t.getCode(),
                t.getLibelle() + " ; rang " + t.getNiveauRang() + " ; " + t.getFrequenceMois() + " mois ; " + t.getDocumentsObligatoires());
        return vueType(t);
    }

    // ================================================================ utilitaires

    private Comite comite(UUID id) { return comites.findById(id).orElseThrow(() -> ApiException.introuvable("Comité")); }
    private Reunion reunion(UUID id) { return reunions.findById(id).orElseThrow(() -> ApiException.introuvable("Réunion")); }

    /** Recalcule le nœud pour la période contenant la date (la période courante par défaut). */
    private void recalculer(UUID noeudId, LocalDate date) {
        LocalDate d = date == null ? LocalDate.now() : date;
        Periode p = periodeRepo.findAllByOrderByDebutAsc().stream()
                .filter(x -> !x.getDebut().isAfter(d) && !x.getFin().isBefore(d)).findFirst().orElse(null);
        if (p == null) p = periodeRepo.findById(noeudService.periodeOuCourante(null)).orElse(null);
        if (p != null) events.publishEvent(new CalculDemande(TenantContext.require(), noeudId, p.getId()));
    }

    static List<String> decouper(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    private static String joindre(List<String> l) {
        return l.stream().filter(Objects::nonNull).map(x -> x.trim().toUpperCase()).filter(x -> !x.isEmpty()).distinct()
                .collect(Collectors.joining(","));
    }

    /** Recalcul après dépôt ou retrait d'un document de réunion. */
    public void documentModifie(UUID reunionId) {
        reunions.findById(reunionId).ifPresent(r -> comites.findById(r.getComiteId())
                .ifPresent(c -> recalculer(c.getNoeudId(), r.getDateTenue() != null ? r.getDateTenue() : r.getDatePrevue())));
    }
}
