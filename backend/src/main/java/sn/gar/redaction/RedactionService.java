package sn.gar.redaction;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.gar.acces.Affectation;
import sn.gar.acces.AffectationRepository;
import sn.gar.acces.RoleMetier;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.acces.Utilisateur;
import sn.gar.acces.UtilisateurRepository;
import sn.gar.cadrage.SourceCadrage;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.commun.UtilisateurCourant;
import sn.gar.credits.ProgrammationCredits;
import sn.gar.credits.ProgrammationCreditsRepository;
import sn.gar.performance.*;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Module Rédaction des documents (spécification v0.2, fiches C.5 à C.7) : DPPD du ministère, PAP des programmes et
 * recueil des PAP, instanciés depuis les gabarits actifs à l'ouverture de la Version initiale (CG-DOC-02).
 * <ul>
 *   <li>chaque section a un rédacteur désigné, seul à en modifier le texte ; les autres commentent (R-DOC-003) ;</li>
 *   <li>les montants ne viennent que des tableaux référencés (R-DOC-004), relus tant que le document est en brouillon
 *       puis figés à la validation, avec l'alerte « source modifiée depuis la validation » (R-DOC-005) ;</li>
 *   <li>circuits CIR-06 (section action : RACTION › RPROG), CIR-07 (PAP : RPROG › CPROG), CIR-08 (DPPD : rédacteurs ›
 *       CPROG › DPB) et CIR-09 (recueil : CPROG › DPB / MS PLF) ; nul ne valide un document dont il a rédigé une
 *       section (R-DOC-010) ;</li>
 *   <li>les phases de la campagne rouvrent, figent puis verrouillent les documents (R-DOC-009).</li>
 * </ul>
 */
@Service
public class RedactionService {
    public static final String DPPD = "DPPD", PAP = "PAP", RECUEIL = "RECUEIL_PAP";
    public static final String BROUILLON = "BROUILLON", SOUMIS = "SOUMIS", VALIDE = "VALIDE", TRANSMIS = "TRANSMIS", VERROUILLE = "VERROUILLE";
    public static final Set<String> PHASES_REDACTION = Set.of("VERSION_INITIALE", "VERSION_ACTUALISEE");
    /** R-DOC-004 : un montant saisi dans le texte (chiffres suivis d'une unité monétaire). */
    private static final Pattern MONTANT = Pattern.compile("\\d[\\d\\s\\u202f\\u00a0.,]*\\s*(F\\s?CFA|FCFA|XOF|francs?|milliards?|millions?|Mds?\\b|Md\\b|M\\s?FCFA)",
            Pattern.CASE_INSENSITIVE);
    private static final Safelist TEXTE_ENRICHI = Safelist.relaxed().removeTags("img", "a").addTags("u", "s");

    private final DocumentGarRepository documents;
    private final SectionDocumentRepository sections;
    private final TableauDocumentRepository tableaux;
    private final CommentaireDocumentRepository commentaires;
    private final GabaritService gabarits;
    private final CatalogueTableaux catalogue;
    private final NoeudRepository noeuds;
    private final AffectationRepository affectations;
    private final UtilisateurRepository utilisateurs;
    private final CampagneCmrRepository campagnes;
    private final ReferentielPerfService referentiel;
    private final WorkflowSaisiePerf workflow;
    private final ProgrammationCreditsRepository programmation;
    private final SourceCadrage cadrage;
    private final HabilitationsPerf hab;
    private final UtilisateurCourant courant;
    private final AuditService audit;
    private final ObjectMapper json;

    public RedactionService(DocumentGarRepository documents, SectionDocumentRepository sections, TableauDocumentRepository tableaux,
                            CommentaireDocumentRepository commentaires, GabaritService gabarits, CatalogueTableaux catalogue,
                            NoeudRepository noeuds, AffectationRepository affectations, UtilisateurRepository utilisateurs,
                            CampagneCmrRepository campagnes, ReferentielPerfService referentiel, WorkflowSaisiePerf workflow,
                            ProgrammationCreditsRepository programmation, SourceCadrage cadrage, HabilitationsPerf hab,
                            UtilisateurCourant courant, AuditService audit, ObjectMapper json) {
        this.documents = documents; this.sections = sections; this.tableaux = tableaux; this.commentaires = commentaires;
        this.gabarits = gabarits; this.catalogue = catalogue; this.noeuds = noeuds; this.affectations = affectations;
        this.utilisateurs = utilisateurs; this.campagnes = campagnes; this.referentiel = referentiel; this.workflow = workflow;
        this.programmation = programmation; this.cadrage = cadrage; this.hab = hab; this.courant = courant; this.audit = audit;
        this.json = json;
    }

    // ================================================================ ouverture et phases (CG-DOC-02, R-DOC-009)

    @EventListener
    public void phaseChangee(PhaseCampagneChangee e) {
        switch (e.apres()) {
            case "VERSION_INITIALE" -> ouvrirDocuments(e.campagne());
            case "VERSION_ACTUALISEE" -> {
                ouvrirDocuments(e.campagne());
                rouvrirSiSourceModifiee(e.campagne());
            }
            case "VERSION_LFI" -> verrouiller(e.campagne());
            default -> {}
        }
    }

    public record Ouverture(int campagne, List<String> crees) {}

    /** Crée, s'ils n'existent pas, le DPPD, un PAP par programme et le recueil des PAP de la campagne (R-DOC-001). */
    @Transactional
    public Ouverture ouvrirDocuments(int campagne) {
        String phase = campagnes.findByExercice(campagne).map(CampagneCmr::getPhase).orElse("VERSION_INITIALE");
        List<String> crees = new ArrayList<>();
        if (documents.findByCampagneAndTypeDocumentAndProgrammeIdIsNull(campagne, DPPD).isEmpty())
            crees.add(creer(DPPD, campagne, null, phase).getCode());
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) {
            Optional<DocumentGar> pap = documents.findByCampagneAndTypeDocumentAndProgrammeId(campagne, PAP, p.getId());
            if (pap.isEmpty()) crees.add(creer(PAP, campagne, p, phase).getCode());
            else ajouterSectionsActionsNouvelles(pap.get());
        }
        if (documents.findByCampagneAndTypeDocumentAndProgrammeIdIsNull(campagne, RECUEIL).isEmpty())
            crees.add(creer(RECUEIL, campagne, null, phase).getCode());
        if (!crees.isEmpty()) audit.tracer("DOCUMENTS_OUVERTS", "CAMPAGNE_CMR", null, "Campagne " + campagne + " : " + String.join(", ", crees));
        return new Ouverture(campagne, crees);
    }

    private DocumentGar creer(String type, int campagne, Noeud programme, String phase) {
        Gabarit g = gabarits.actif(type);
        DocumentGar d = new DocumentGar();
        d.setTypeDocument(type);
        d.setGabaritId(g.getId());
        d.setCampagne(campagne);
        d.setProgrammeId(programme == null ? null : programme.getId());
        d.setPhase(phase);
        d.setCode(switch (type) {
            case PAP -> "PAP-" + (campagne + 1) + "-P" + programme.getCode();
            case DPPD -> "DPPD-" + (campagne + 1) + "-" + (campagne + 3);
            default -> "RECUEIL-PAP-" + (campagne + 1);
        });
        documents.save(d);
        int ordre = 0;
        for (SectionGabarit sg : gabarits.sections(g.getId())) {
            switch (sg.getRepetition()) {
                case "PAR_ACTION" -> {
                    if (programme == null) continue;
                    int k = 1;
                    for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(programme.getId()))
                        creerSection(d, sg, ++ordre, sg.getNumero() + "." + k++, sg.getTitre() + " — action " + a.getCode() + " " + a.getLibelle(), a);
                }
                case "PAR_PROGRAMME" -> {
                    int k = 1;
                    for (Noeud p : programme != null ? List.of(programme) : noeuds.findByParentIdIsNullOrderByCodeAsc())
                        creerSection(d, sg, ++ordre, sg.getNumero() + "." + k++, sg.getTitre() + " — programme " + p.getCode() + " " + p.getLibelle(), p);
                }
                default -> creerSection(d, sg, ++ordre, sg.getNumero(), sg.getTitre(), programme);
            }
        }
        return d;
    }

    private SectionDocument creerSection(DocumentGar d, SectionGabarit sg, int ordre, String numero, String titre, Noeud porteur) {
        SectionDocument s = new SectionDocument();
        s.setDocumentId(d.getId());
        s.setSectionGabaritId(sg.getId());
        s.setOrdre(ordre);
        s.setNumero(numero);
        s.setTitre(titre.length() > 250 ? titre.substring(0, 250) : titre);
        s.setNoeudId(porteur == null ? null : porteur.getId());
        s.setProfilRedacteur(sg.getProfilRedacteur());
        s.setRedacteurId(redacteurParDefaut(sg.getProfilRedacteur(), porteur));
        sections.save(s);
        int k = 1;
        for (String t : GabaritService.tableaux(sg.getTableauxPredefinis())) {
            TableauDocument x = new TableauDocument();
            x.setSectionId(s.getId());
            x.setOrdre(k++);
            String[] parts = t.split(":", 2);
            x.setCodeCatalogue(parts[0]);
            x.setParametres(parts.length > 1 ? parametresJson(parts[1]) : null);
            tableaux.save(x);
        }
        return s;
    }

    /** SA-1 de CG-DOC-02 : une action créée en cours de campagne reçoit sa section, signalée. */
    private void ajouterSectionsActionsNouvelles(DocumentGar d) {
        if (!BROUILLON.equals(d.getStatut())) return;
        List<SectionDocument> ls = sections.findByDocumentIdOrderByOrdreAsc(d.getId());
        Set<UUID> couvertes = new HashSet<>();
        ls.forEach(s -> { if (s.getNoeudId() != null) couvertes.add(s.getNoeudId()); });
        int ordre = ls.stream().mapToInt(SectionDocument::getOrdre).max().orElse(0);
        for (SectionGabarit sg : gabarits.sections(d.getGabaritId())) {
            if (!"PAR_ACTION".equals(sg.getRepetition())) continue;
            for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(d.getProgrammeId())) {
                if (couvertes.contains(a.getId())) continue;
                SectionDocument s = creerSection(d, sg, ++ordre, sg.getNumero() + "." + a.getCode(),
                        sg.getTitre() + " — action " + a.getCode() + " " + a.getLibelle(), a);
                s.setSignalement("Action créée en cours de campagne : section ajoutée");
                sections.save(s);
            }
        }
    }

    private String parametresJson(String s) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String kv : s.split(";")) {
            String[] p = kv.split("=", 2);
            if (p.length == 2) m.put(p[0].trim(), p[1].trim());
        }
        try { return json.writeValueAsString(m); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Rédacteur par défaut : le titulaire du profil sur le programme ou l'action, à défaut au niveau du ministère. */
    private UUID redacteurParDefaut(String profil, Noeud porteur) {
        if (profil == null) return null;
        RoleMetier r;
        try { r = RoleMetier.valueOf(profil); } catch (IllegalArgumentException e) { return null; }
        LocalDate auj = LocalDate.now();
        List<Affectation> l = affectations.findByRole(r).stream().filter(a -> a.estActive(auj))
                .sorted(Comparator.comparing(Affectation::getCreeLe)).toList();
        if (porteur != null)
            for (Affectation a : l) if (porteur.getId().equals(a.getNoeudId())) return a.getUtilisateurId();
        for (Affectation a : l) if (a.getNoeudId() == null) return a.getUtilisateurId();
        return null;
    }

    private void rouvrirSiSourceModifiee(int campagne) {
        for (DocumentGar d : documents.findByCampagneOrderByTypeDocumentAscCodeAsc(campagne)) {
            if (!VALIDE.equals(d.getStatut()) && !TRANSMIS.equals(d.getStatut())) continue;
            List<Alerte> alertes = alertesSource(d);
            if (alertes.isEmpty()) continue;
            Set<UUID> concernees = new HashSet<>(alertes.stream().map(Alerte::sectionId).toList());
            for (SectionDocument s : sections.findByDocumentIdOrderByOrdreAsc(d.getId()))
                if (concernees.contains(s.getId())) {
                    s.setARelire(true);
                    s.setSignalement("Source modifiée depuis la validation : section à relire");
                    sections.save(s);
                }
            d.setStatut(BROUILLON);
            d.setPhase("VERSION_ACTUALISEE");
            d.setValidePar(null);
            d.setValideLe(null);
            documents.save(d);
            evenement(d, null, "REOUVERTURE", "Version actualisée : " + alertes.size() + " tableau(x) modifié(s) depuis la validation, document repassé en brouillon");
            audit.tracer("DOCUMENT_ROUVERT", "DOCUMENT", d.getId(), d.getCode() + " : source modifiée depuis la validation (R-DOC-009)");
        }
    }

    private void verrouiller(int campagne) {
        for (DocumentGar d : documents.findByCampagneOrderByTypeDocumentAscCodeAsc(campagne)) {
            if (VERROUILLE.equals(d.getStatut())) continue;
            figer(d);
            d.setStatut(VERROUILLE);
            d.setPhase("VERSION_LFI");
            documents.save(d);
            audit.tracer("DOCUMENT_VERROUILLE", "DOCUMENT", d.getId(), d.getCode() + " : version LFI archivée");
        }
    }

    // ================================================================ lecture des tableaux

    private Map<String, String> parametres(TableauDocument t) {
        if (t.getParametres() == null) return Map.of();
        try { return json.readValue(t.getParametres(), new TypeReference<Map<String, String>>() {}); }
        catch (Exception e) { return Map.of(); }
    }

    private CatalogueTableaux.Tableau lireSource(DocumentGar d, TableauDocument t) {
        return catalogue.lire(t.getCodeCatalogue(), parametres(t), d.getCampagne(), d.getProgrammeId());
    }

    private String empreinte(CatalogueTableaux.Tableau t) {
        try {
            String s = json.writeValueAsString(List.of(t.disponible(), t.colonnes(), t.lignes()));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Relit le tableau (document en brouillon) : date de lecture, version source ; signale la section si les données ont changé. */
    private CatalogueTableaux.Tableau relire(DocumentGar d, SectionDocument s, TableauDocument t) {
        CatalogueTableaux.Tableau v = lireSource(d, t);
        String e = empreinte(v);
        if (t.getEmpreinte() != null && !t.getEmpreinte().equals(e) && s.getContenu() != null && !s.getContenu().isBlank()) {
            s.setARelire(true);
            s.setSignalement("Les données du tableau " + t.getCodeCatalogue() + " ont changé depuis la dernière lecture : texte à relire");
            sections.save(s);
        }
        t.setEmpreinte(e);
        t.setLuLe(OffsetDateTime.now());
        t.setVersionSource(v.versionSource() == null ? null : v.versionSource().length() > 120 ? v.versionSource().substring(0, 120) : v.versionSource());
        tableaux.save(t);
        return v;
    }

    private CatalogueTableaux.Tableau instantane(TableauDocument t) {
        try { return json.readValue(t.getInstantane(), CatalogueTableaux.Tableau.class); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Fige tous les tableaux du document (instantané, date, version source, empreinte). */
    private void figer(DocumentGar d) {
        for (SectionDocument s : sections.findByDocumentIdOrderByOrdreAsc(d.getId()))
            for (TableauDocument t : tableaux.findBySectionIdOrderByOrdreAsc(s.getId())) {
                CatalogueTableaux.Tableau v = lireSource(d, t);
                try { t.setInstantane(json.writeValueAsString(v)); } catch (Exception e) { throw new IllegalStateException(e); }
                t.setEmpreinteInstantane(empreinte(v));
                t.setEmpreinte(t.getEmpreinteInstantane());
                t.setInstantaneLe(OffsetDateTime.now());
                t.setLuLe(t.getInstantaneLe());
                t.setVersionSource(v.versionSource() == null ? null : v.versionSource().length() > 120 ? v.versionSource().substring(0, 120) : v.versionSource());
                tableaux.save(t);
            }
    }

    public record Alerte(UUID sectionId, String section, String tableau, OffsetDateTime figeLe) {}

    /** R-DOC-005 : tableaux d'un document figé dont la source a changé depuis la validation. */
    private List<Alerte> alertesSource(DocumentGar d) {
        List<Alerte> l = new ArrayList<>();
        if (BROUILLON.equals(d.getStatut()) || SOUMIS.equals(d.getStatut())) return l;
        for (SectionDocument s : sections.findByDocumentIdOrderByOrdreAsc(d.getId()))
            for (TableauDocument t : tableaux.findBySectionIdOrderByOrdreAsc(s.getId())) {
                if (t.getEmpreinteInstantane() == null) continue;
                if (!t.getEmpreinteInstantane().equals(empreinte(lireSource(d, t))))
                    l.add(new Alerte(s.getId(), s.getNumero() + " " + s.getTitre(), t.getCodeCatalogue(), t.getInstantaneLe()));
            }
        return l;
    }

    // ================================================================ vues

    public record DroitsDocument(boolean soumettre, boolean valider, boolean retourner, boolean transmettre, boolean generer,
                                 boolean reattribuer, boolean commenter) {}
    public record Controle(String code, String libelle, String niveau, boolean satisfait) {}
    public record DocumentResume(UUID id, String code, String typeDocument, int campagne, UUID programmeId, String programme,
                                 String phase, String statut, int nbSections, int nbRedigees, int nbBloquants,
                                 boolean sourceModifiee, OffsetDateTime valideLe, String gabarit) {}
    public record Documents(int campagne, String phase, boolean ouverts, boolean peutOuvrir, List<DocumentResume> documents,
                            List<Integer> campagnes) {}

    @Transactional
    public Documents lister(Integer campagne) {
        int c = campagne != null ? campagne : campagnes.findByExercice(LocalDate.now().getYear()).map(CampagneCmr::getExercice)
                .orElse(LocalDate.now().getYear());
        String phase = campagnes.findByExercice(c).map(CampagneCmr::getPhase).orElse(null);
        List<DocumentResume> l = new ArrayList<>();
        for (DocumentGar d : documents.findByCampagneOrderByTypeDocumentAscCodeAsc(c)) {
            if (!visible(d)) continue;
            l.add(resume(d));
        }
        l.sort(Comparator.comparing((DocumentResume r) -> List.of(DPPD, PAP, RECUEIL).indexOf(r.typeDocument())).thenComparing(DocumentResume::code));
        TreeSet<Integer> cs = new TreeSet<>(Comparator.reverseOrder());
        documents.findAllByOrderByCampagneDesc().forEach(d -> cs.add(d.getCampagne()));
        cs.add(c);
        return new Documents(c, phase, !l.isEmpty(), hab.peutGlobal(Permission.PILOTER_CAMPAGNE), l, new ArrayList<>(cs));
    }

    private DocumentResume resume(DocumentGar d) {
        List<SectionDocument> ls = sections.findByDocumentIdOrderByOrdreAsc(d.getId());
        int redigees = (int) ls.stream().filter(this::redigee).count();
        int bloquants = BROUILLON.equals(d.getStatut()) ? (int) controles(d, ls).stream().filter(x -> !x.satisfait() && "BLOQUANT".equals(x.niveau())).count() : 0;
        Noeud p = d.getProgrammeId() == null ? null : noeuds.findById(d.getProgrammeId()).orElse(null);
        return new DocumentResume(d.getId(), d.getCode(), d.getTypeDocument(), d.getCampagne(), d.getProgrammeId(),
                p == null ? null : p.getCode() + " " + p.getLibelle(), d.getPhase(), d.getStatut(), ls.size(), redigees, bloquants,
                !alertesSource(d).isEmpty(), d.getValideLe(), gabarits.gabarit(d.getGabaritId()).getCode());
    }

    private boolean visible(DocumentGar d) {
        if (d.getProgrammeId() == null) return true;
        return noeuds.findById(d.getProgrammeId()).map(hab::peutVoir).orElse(false);
    }

    private boolean redigee(SectionDocument s) {
        if ("INTEGREE".equals(s.getStatut())) return true;
        if ("PAR_ACTION".equals(repetition(s))) return false;
        if ("TABLEAU".equals(nature(s))) return true;
        return s.getContenu() != null && !Jsoup.parse(s.getContenu()).text().isBlank();
    }

    private final Map<UUID, SectionGabarit> cacheSg = new java.util.concurrent.ConcurrentHashMap<>();

    private SectionGabarit sg(SectionDocument s) {
        return cacheSg.computeIfAbsent(s.getSectionGabaritId(), id -> gabarits.sections(gabarits.gabarit(
                documents.findById(s.getDocumentId()).orElseThrow().getGabaritId()).getId()).stream()
                .filter(x -> x.getId().equals(id)).findFirst().orElseThrow());
    }

    private String nature(SectionDocument s) { return sg(s).getNature(); }
    private String repetition(SectionDocument s) { return sg(s).getRepetition(); }

    public record TableauVue(UUID id, String code, Map<String, String> parametres, OffsetDateTime luLe, String versionSource,
                             boolean fige, OffsetDateTime figeLe, boolean sourceModifiee, CatalogueTableaux.Tableau donnees) {}
    public record CommentaireVue(UUID id, UUID sectionId, String auteur, String casquette, String texte, String statut,
                                 String evenement, OffsetDateTime creeLe) {}
    public record DroitsSection(boolean rediger, boolean soumettre, boolean integrer, boolean renvoyer, boolean reattribuer) {}
    public record SectionVue(UUID id, int ordre, String numero, String titre, String nature, boolean obligatoire, String repetition,
                             String consigne, UUID noeudId, UUID redacteurId, String redacteur, String profilRedacteur,
                             String profilLibelle, String contenu, String statut, boolean redigee, boolean aRelire,
                             String signalement, OffsetDateTime modifieLe, List<TableauVue> tableaux, DroitsSection droits) {}
    public record Redacteur(UUID id, String nom) {}
    public record DocumentVue(UUID id, String code, String typeDocument, String titre, int campagne, UUID programmeId,
                              String programme, String phase, String phaseCampagne, String statut, String gabarit,
                              OffsetDateTime soumisLe, OffsetDateTime valideLe, OffsetDateTime transmisLe, String motif,
                              List<SectionVue> sections, List<Controle> controles, List<Alerte> alertes,
                              List<CommentaireVue> commentaires, DroitsDocument droits, List<Redacteur> redacteurs,
                              List<CatalogueTableaux.Entree> catalogue, List<DocumentResume> paps) {}

    @Transactional
    public DocumentVue lire(UUID id) {
        DocumentGar d = document(id);
        if (!visible(d)) throw ApiException.interdit("Ce document est hors de votre périmètre");
        boolean vivant = BROUILLON.equals(d.getStatut()) || SOUMIS.equals(d.getStatut());
        List<SectionDocument> ls = sections.findByDocumentIdOrderByOrdreAsc(d.getId());
        Set<UUID> alertees = new HashSet<>();
        List<Alerte> alertes = vivant ? List.of() : alertesSource(d);
        alertes.forEach(a -> alertees.add(a.sectionId()));
        Map<UUID, String> noms = new HashMap<>();
        List<SectionVue> vs = new ArrayList<>();
        for (SectionDocument s : ls) {
            List<TableauVue> tv = new ArrayList<>();
            for (TableauDocument t : tableaux.findBySectionIdOrderByOrdreAsc(s.getId())) {
                CatalogueTableaux.Tableau v = vivant ? relire(d, s, t) : t.getInstantane() != null ? instantane(t) : lireSource(d, t);
                tv.add(new TableauVue(t.getId(), t.getCodeCatalogue(), parametres(t), t.getLuLe(), t.getVersionSource(), !vivant,
                        t.getInstantaneLe(), !vivant && alertees.contains(s.getId()), v));
            }
            SectionGabarit g = sg(s);
            vs.add(new SectionVue(s.getId(), s.getOrdre(), s.getNumero(), s.getTitre(), g.getNature(), g.isObligatoire(), g.getRepetition(),
                    g.getConsigne(), s.getNoeudId(), s.getRedacteurId(), nom(s.getRedacteurId(), noms), s.getProfilRedacteur(),
                    GabaritService.libelleProfil(s.getProfilRedacteur()), s.getContenu(), s.getStatut(), redigee(s), s.isARelire(),
                    s.getSignalement(), s.getModifieLe(), tv, droits(d, s)));
        }
        Noeud p = d.getProgrammeId() == null ? null : noeuds.findById(d.getProgrammeId()).orElse(null);
        String phaseCampagne = campagnes.findByExercice(d.getCampagne()).map(CampagneCmr::getPhase).orElse(null);
        List<CommentaireVue> cs = commentaires.findByDocumentIdOrderByCreeLeAsc(d.getId()).stream()
                .map(c -> new CommentaireVue(c.getId(), c.getSectionId(), c.getAuteur(), c.getCasquette(), c.getTexte(), c.getStatut(),
                        c.getEvenement(), c.getCreeLe())).toList();
        List<DocumentResume> paps = RECUEIL.equals(d.getTypeDocument())
                ? documents.findByCampagneAndTypeDocument(d.getCampagne(), PAP).stream().sorted(Comparator.comparing(DocumentGar::getCode))
                .map(this::resume).toList() : List.of();
        return new DocumentVue(d.getId(), d.getCode(), d.getTypeDocument(), titre(d, p), d.getCampagne(), d.getProgrammeId(),
                p == null ? null : p.getCode() + " " + p.getLibelle(), d.getPhase(), phaseCampagne, d.getStatut(),
                gabarits.gabarit(d.getGabaritId()).getCode(), d.getSoumisLe(), d.getValideLe(), d.getTransmisLe(), d.getMotif(), vs,
                controles(d, ls), alertes, cs, droits(d, ls), redacteurs(d), CatalogueTableaux.CATALOGUE, paps);
    }

    static String titre(DocumentGar d, Noeud p) {
        return switch (d.getTypeDocument()) {
            case PAP -> "Projet annuel de performance " + (d.getCampagne() + 1) + " — programme " + (p == null ? "" : p.getCode() + " " + p.getLibelle());
            case DPPD -> "Document de programmation pluriannuelle des dépenses " + (d.getCampagne() + 1) + "-" + (d.getCampagne() + 3);
            default -> "Recueil des projets annuels de performance " + (d.getCampagne() + 1);
        };
    }

    private String nom(UUID id, Map<UUID, String> cache) {
        if (id == null) return null;
        return cache.computeIfAbsent(id, k -> utilisateurs.findById(k).map(u -> (u.getPrenom() == null ? "" : u.getPrenom() + " ")
                + (u.getNom() == null ? u.getIdentifiant() : u.getNom())).orElse("?"));
    }

    /** Utilisateurs pouvant recevoir une section : titulaires d'un profil rédacteur dans le périmètre du document. */
    private List<Redacteur> redacteurs(DocumentGar d) {
        Set<UUID> ids = new LinkedHashSet<>();
        LocalDate auj = LocalDate.now();
        for (RoleMetier r : RoleMetier.values()) {
            if (!r.getPermissions().contains(Permission.REDIGER_DOCUMENT)) continue;
            for (Affectation a : affectations.findByRole(r)) {
                if (!a.estActive(auj)) continue;
                if (d.getProgrammeId() != null && a.getNoeudId() != null) {
                    Noeud n = noeuds.findById(a.getNoeudId()).orElse(null);
                    if (n == null || !(n.getId().equals(d.getProgrammeId()) || d.getProgrammeId().equals(n.getParentId()))) continue;
                }
                ids.add(a.getUtilisateurId());
            }
        }
        Map<UUID, String> noms = new HashMap<>();
        return ids.stream().map(i -> new Redacteur(i, nom(i, noms))).sorted(Comparator.comparing(Redacteur::nom)).toList();
    }

    // ================================================================ droits

    private Noeud programme(DocumentGar d) { return d.getProgrammeId() == null ? null : hab.noeud(d.getProgrammeId()); }

    private boolean phaseRedaction(DocumentGar d) {
        return campagnes.findByExercice(d.getCampagne()).map(c -> PHASES_REDACTION.contains(c.getPhase())).orElse(false);
    }

    private boolean peutSoumettre(DocumentGar d) {
        return switch (d.getTypeDocument()) {
            case PAP -> hab.peut(programme(d), Permission.SOUMETTRE_DOCUMENT);
            case DPPD -> hab.peutGlobal(Permission.ECRIRE_OBJECTIF_GENERAL) || hab.peutGlobal(Permission.CONSOLIDER_DOCUMENT);
            default -> false;
        };
    }

    private DroitsDocument droits(DocumentGar d, List<SectionDocument> ls) {
        boolean ouvert = phaseRedaction(d);
        boolean cprog = d.getProgrammeId() == null ? hab.peutGlobal(Permission.VALIDER_CPROG) : hab.peut(programme(d), Permission.VALIDER_CPROG);
        boolean consolider = hab.peutGlobal(Permission.CONSOLIDER_DOCUMENT);
        boolean retour = d.getProgrammeId() == null ? hab.peutGlobal(Permission.RETOURNER_PERF) : hab.peut(programme(d), Permission.RETOURNER_PERF);
        return new DroitsDocument(
                ouvert && BROUILLON.equals(d.getStatut()) && !RECUEIL.equals(d.getTypeDocument()) && peutSoumettre(d),
                SOUMIS.equals(d.getStatut()) && cprog,
                SOUMIS.equals(d.getStatut()) && (retour || cprog),
                VALIDE.equals(d.getStatut()) && consolider && !PAP.equals(d.getTypeDocument()),
                RECUEIL.equals(d.getTypeDocument()) && BROUILLON.equals(d.getStatut()) && consolider,
                ouvert && BROUILLON.equals(d.getStatut()) && (consolider || (d.getProgrammeId() != null && hab.peut(programme(d), Permission.INTEGRER_SECTION))),
                peutCommenter(d));
    }

    private boolean peutCommenter(DocumentGar d) {
        Noeud p = programme(d);
        return hab.peut(p, Permission.COMMENTER) || hab.peut(p, Permission.REDIGER_DOCUMENT) || hab.peutGlobal(Permission.RECEVOIR_DOCUMENT)
                || (p != null && noeuds.findByParentIdOrderByCodeAsc(p.getId()).stream().anyMatch(a -> hab.peut(a, Permission.COMMENTER)));
    }

    private DroitsSection droits(DocumentGar d, SectionDocument s) {
        boolean ouvert = phaseRedaction(d) && BROUILLON.equals(d.getStatut());
        boolean moi = s.getRedacteurId() != null && s.getRedacteurId().equals(hab.moi());
        boolean action = "PAR_ACTION".equals(repetition(s));
        boolean rprog = d.getProgrammeId() != null && hab.peut(programme(d), Permission.INTEGRER_SECTION);
        boolean modifiable = !"SOUMISE".equals(s.getStatut()) && !"INTEGREE".equals(s.getStatut());
        return new DroitsSection(ouvert && moi && modifiable,
                ouvert && moi && action && modifiable,
                ouvert && action && rprog && "SOUMISE".equals(s.getStatut()) && !moi,
                ouvert && action && rprog && ("SOUMISE".equals(s.getStatut()) || "INTEGREE".equals(s.getStatut())),
                ouvert && (hab.peutGlobal(Permission.CONSOLIDER_DOCUMENT) || rprog));
    }

    // ================================================================ contrôles (R-DOC-006, R-DOC-007)

    private List<Controle> controles(DocumentGar d, List<SectionDocument> ls) {
        List<Controle> c = new ArrayList<>();
        if (RECUEIL.equals(d.getTypeDocument())) {
            List<DocumentGar> paps = documents.findByCampagneAndTypeDocument(d.getCampagne(), PAP);
            long ko = paps.stream().filter(x -> !VALIDE.equals(x.getStatut()) && !TRANSMIS.equals(x.getStatut()) && !VERROUILLE.equals(x.getStatut())).count();
            c.add(new Controle("R-DOC-008", ko == 0 ? "Tous les PAP du ministère sont validés"
                    : ko + " PAP sur " + paps.size() + " non validé(s) : génération du recueil impossible", "BLOQUANT", ko == 0));
            boolean pres = ls.stream().allMatch(this::redigee);
            c.add(new Controle("R-DOC-003", pres ? "Présentation générale rédigée" : "Présentation générale du ministère (CEP) à rédiger", "BLOQUANT", pres));
            return c;
        }
        List<String> manquantes = new ArrayList<>(), actions = new ArrayList<>(), nonLus = new ArrayList<>();
        for (SectionDocument s : ls) {
            SectionGabarit g = sg(s);
            if ("PAR_ACTION".equals(g.getRepetition()) && !"INTEGREE".equals(s.getStatut())) actions.add(s.getNumero());
            else if (g.isObligatoire() && !redigee(s)) manquantes.add(s.getNumero());
            for (TableauDocument t : tableaux.findBySectionIdOrderByOrdreAsc(s.getId())) if (t.getLuLe() == null) nonLus.add(t.getCodeCatalogue());
        }
        c.add(new Controle("SECTIONS", manquantes.isEmpty() ? "Sections obligatoires rédigées"
                : "Sections obligatoires à rédiger : " + String.join(", ", manquantes), "BLOQUANT", manquantes.isEmpty()));
        if (PAP.equals(d.getTypeDocument()))
            c.add(new Controle("CIR-06", actions.isEmpty() ? "Sections action intégrées par le RPROG"
                    : "Sections action à soumettre ou à intégrer : " + String.join(", ", actions), "BLOQUANT", actions.isEmpty()));
        c.add(new Controle("R-DOC-005", nonLus.isEmpty() ? "Tableaux référencés lus à la source"
                : "Tableaux jamais lus à la source : " + String.join(", ", nonLus), "BLOQUANT", nonLus.isEmpty()));
        // R-DOC-007 : prérequis de données (à arbitrer, PO-DOC-04)
        List<Noeud> progs = d.getProgrammeId() != null ? List.of(programme(d)) : noeuds.findByParentIdIsNullOrderByCodeAsc();
        List<String> cmrNonValide = new ArrayList<>();
        List<UUID> acts = new ArrayList<>();
        for (Noeud p : progs) for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
            acts.add(a.getId());
            if (referentiel.indicateursAction(a.getId(), d.getCampagne() + 1).isEmpty()) continue;
            if (!HabilitationsPerf.VALIDE.equals(workflow.etat(WorkflowSaisiePerf.CIBLES, a.getId(), d.getCampagne(), -1).getEtat()))
                cmrNonValide.add(a.getCode());
        }
        c.add(new Controle("R-DOC-007", cmrNonValide.isEmpty() ? "CMR validé par le CPROG"
                : "CMR non validé pour les actions " + String.join(", ", cmrNonValide), "BLOQUANT", cmrNonValide.isEmpty()));
        List<ProgrammationCredits> pc = programmation.findByActionIdInAndExerciceIn(acts, List.of(d.getCampagne() + 1));
        boolean tbd = !pc.isEmpty() && pc.stream().noneMatch(x -> "BROUILLON".equals(x.getStatutTbd()));
        String quoi = PAP.equals(d.getTypeDocument()) ? "TBD " + (d.getCampagne() + 1) : "Ventilation DPPD";
        c.add(new Controle("R-DOC-007", pc.isEmpty() ? quoi + " non disponible au MS Crédits"
                : tbd ? quoi + " soumis au MS Crédits" : quoi + " encore en brouillon au MS Crédits", "BLOQUANT", tbd));
        if (DPPD.equals(d.getTypeDocument())) {
            List<SourceCadrage.Enveloppe> env = cadrage.enveloppes(null, d.getCampagne());
            if (env.isEmpty())
                c.add(new Controle("R-DOC-006", "Enveloppes non notifiées par le MS Cadrage : équilibre ventilation / enveloppe non vérifiable (avertissement)",
                        "AVERTISSEMENT", false));
            else {
                List<String> ecarts = new ArrayList<>();
                for (SourceCadrage.Enveloppe e : env) {
                    java.math.BigDecimal v = programmation.findByActionIdInAndExerciceIn(acts, List.of(e.annee())).stream()
                            .map(ProgrammationCredits::cp).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
                    if (v.compareTo(e.cp()) != 0) ecarts.add(e.annee() + " : écart " + CatalogueTableaux.nombre(v.subtract(e.cp())));
                }
                c.add(new Controle("R-DOC-006", ecarts.isEmpty() ? "Ventilation égale aux enveloppes notifiées"
                        : "Total ministère différent de l'enveloppe notifiée (" + String.join(" ; ", ecarts) + ")", "BLOQUANT", ecarts.isEmpty()));
            }
        }
        return c;
    }

    // ================================================================ sections (CG-DOC-03, CIR-06)

    public record SectionForm(String contenu) {}

    @Transactional
    public void enregistrerSection(UUID sectionId, SectionForm f) {
        SectionDocument s = section(sectionId);
        DocumentGar d = document(s.getDocumentId());
        exigerRedaction(d);
        if (!hab.moi().equals(s.getRedacteurId()))
            throw ApiException.interdit("Seul le rédacteur désigné modifie le texte de cette section ; les autres profils la commentent (R-DOC-003)");
        if ("SOUMISE".equals(s.getStatut()) || "INTEGREE".equals(s.getStatut()))
            throw ApiException.conflit("Section soumise ou intégrée : elle doit être renvoyée avant toute modification");
        if ("TABLEAU".equals(nature(s))) throw ApiException.invalide("Section de nature tableau : pas de texte à rédiger");
        String html = f == null || f.contenu() == null ? "" : Jsoup.clean(f.contenu(), TEXTE_ENRICHI);
        String texte = Jsoup.parse(html).text();
        var m = MONTANT.matcher(texte);
        if (m.find()) throw ApiException.invalide("Montant saisi dans le texte (« " + m.group().trim()
                + " ») : seuls les tableaux référencés affichent des montants (R-DOC-004)");
        s.setContenu(html.isBlank() ? null : html);
        s.setStatut(texte.isBlank() ? "NON_COMMENCEE" : BROUILLON);
        s.setARelire(false);
        s.setSignalement(null);
        s.setModifiePar(hab.moi());
        s.setModifieLe(OffsetDateTime.now());
        sections.save(s);
        audit.tracer("SECTION_REDIGEE", "SECTION_DOCUMENT", s.getId(), d.getCode() + " § " + s.getNumero() + " (" + texte.length() + " caractères)");
    }

    @Transactional
    public void transitionSection(UUID sectionId, String quoi, String motif) {
        SectionDocument s = section(sectionId);
        DocumentGar d = document(s.getDocumentId());
        exigerRedaction(d);
        DroitsSection dr = droits(d, s);
        String avant = s.getStatut();
        switch (quoi) {
            case "soumettre" -> {
                if (!dr.soumettre()) throw ApiException.interdit("Seul le rédacteur d'une section action la soumet au RPROG (CIR-06)");
                if (s.getContenu() == null || Jsoup.parse(s.getContenu()).text().isBlank()) throw ApiException.invalide("Section vide");
                s.setStatut("SOUMISE");
                evenement(d, s, "SOUMISSION", "Section " + s.getNumero() + " soumise au RPROG");
            }
            case "integrer" -> {
                if (!dr.integrer()) throw ApiException.interdit("Le RPROG intègre les sections action soumises, sauf les siennes (R-DOC-010)");
                s.setStatut("INTEGREE");
                evenement(d, s, "INTEGRATION", "Section " + s.getNumero() + " intégrée au PAP");
            }
            case "renvoyer" -> {
                if (!dr.renvoyer()) throw ApiException.interdit("Seul le RPROG renvoie une section action à son rédacteur");
                if (motif == null || motif.isBlank()) throw ApiException.invalide("Motif du renvoi requis");
                s.setStatut(BROUILLON);
                evenement(d, s, "RETOUR_CORRECTION", motif.trim());
            }
            default -> throw ApiException.invalide("Action inconnue : " + quoi);
        }
        sections.save(s);
        audit.tracer("SECTION_" + quoi.toUpperCase(Locale.ROOT), "SECTION_DOCUMENT", s.getId(), d.getCode() + " § " + s.getNumero() + " : " + avant + " → " + s.getStatut());
    }

    @Transactional
    public void reattribuer(UUID sectionId, UUID utilisateurId) {
        SectionDocument s = section(sectionId);
        DocumentGar d = document(s.getDocumentId());
        exigerRedaction(d);
        if (!droits(d, s).reattribuer()) throw ApiException.interdit("Le RPROG (PAP) ou le CPROG réattribue les sections");
        if (redacteurs(d).stream().noneMatch(r -> r.id().equals(utilisateurId)))
            throw ApiException.invalide("Ce compte n'a pas de profil rédacteur dans le périmètre du document");
        UUID avant = s.getRedacteurId();
        s.setRedacteurId(utilisateurId);
        sections.save(s);
        Map<UUID, String> noms = new HashMap<>();
        evenement(d, s, "REATTRIBUTION", "Section " + s.getNumero() + " attribuée à " + nom(utilisateurId, noms));
        audit.tracer("SECTION_REATTRIBUEE", "SECTION_DOCUMENT", s.getId(), d.getCode() + " § " + s.getNumero() + " : "
                + nom(avant, noms) + " → " + nom(utilisateurId, noms));
    }

    // ================================================================ tableaux référencés (CG-DOC-04)

    public record TableauForm(String code, Map<String, String> parametres) {}

    @Transactional
    public void ajouterTableau(UUID sectionId, TableauForm f) {
        SectionDocument s = section(sectionId);
        DocumentGar d = document(s.getDocumentId());
        exigerRedaction(d);
        if (!droits(d, s).rediger()) throw ApiException.interdit("Seul le rédacteur de la section y insère un tableau");
        if ("TEXTE".equals(nature(s))) throw ApiException.invalide("Section de nature texte : aucun tableau ne s'y insère");
        CatalogueTableaux.Entree e = CatalogueTableaux.entree(f.code()).orElseThrow(() -> ApiException.invalide("Tableau absent du catalogue"));
        TableauDocument t = new TableauDocument();
        t.setSectionId(s.getId());
        t.setOrdre(tableaux.findBySectionIdOrderByOrdreAsc(s.getId()).size() + 1);
        t.setCodeCatalogue(e.code());
        try { t.setParametres(f.parametres() == null || f.parametres().isEmpty() ? null : json.writeValueAsString(f.parametres())); }
        catch (Exception x) { throw new IllegalStateException(x); }
        tableaux.save(t);
        relire(d, s, t);
        audit.tracer("TABLEAU_INSERE", "SECTION_DOCUMENT", s.getId(), d.getCode() + " § " + s.getNumero() + " : " + e.code());
    }

    @Transactional
    public void retirerTableau(UUID tableauId) {
        TableauDocument t = tableaux.findById(tableauId).orElseThrow(() -> ApiException.introuvable("Tableau"));
        SectionDocument s = section(t.getSectionId());
        DocumentGar d = document(s.getDocumentId());
        exigerRedaction(d);
        if (!droits(d, s).rediger()) throw ApiException.interdit("Seul le rédacteur de la section en retire un tableau");
        if (GabaritService.tableaux(sg(s).getTableauxPredefinis()).stream().anyMatch(x -> x.split(":")[0].equals(t.getCodeCatalogue())))
            throw ApiException.conflit("Tableau prévu par le gabarit : il ne peut pas être retiré (R-DOC-002)");
        tableaux.delete(t);
        audit.tracer("TABLEAU_RETIRE", "SECTION_DOCUMENT", s.getId(), d.getCode() + " § " + s.getNumero() + " : " + t.getCodeCatalogue());
    }

    // ================================================================ document (CIR-07, CIR-08, CIR-09)

    @Transactional
    public DocumentVue transition(UUID id, String quoi, String motif) {
        DocumentGar d = document(id);
        if (!visible(d)) throw ApiException.interdit("Ce document est hors de votre périmètre");
        List<SectionDocument> ls = sections.findByDocumentIdOrderByOrdreAsc(d.getId());
        DroitsDocument dr = droits(d, ls);
        String avant = d.getStatut();
        switch (quoi) {
            case "soumettre" -> {
                if (!dr.soumettre()) throw ApiException.interdit(PAP.equals(d.getTypeDocument())
                        ? "Le RPROG soumet le PAP de son programme au CPROG" : "La CEP ou le CPROG soumet le DPPD");
                lire(id);   // relecture des tableaux avant contrôle
                List<Controle> ko = controles(d, ls).stream().filter(x -> !x.satisfait() && "BLOQUANT".equals(x.niveau())).toList();
                if (!ko.isEmpty()) throw ApiException.invalide("Soumission impossible : " + String.join(" ; ", ko.stream().map(Controle::libelle).toList()));
                d.setStatut(SOUMIS);
                d.setSoumisPar(hab.moi());
                d.setSoumisLe(OffsetDateTime.now());
                d.setMotif(null);
                evenement(d, null, "SOUMISSION", "Document soumis au CPROG");
            }
            case "valider" -> {
                if (!dr.valider()) throw ApiException.interdit("Le CPROG valide les documents soumis");
                hab.exigerAutreQueAuteur(d.getSoumisPar());
                if (ls.stream().anyMatch(s -> hab.moi().equals(s.getRedacteurId()) && s.getContenu() != null))
                    throw ApiException.interdit("Vous avez rédigé une section de ce document : sa validation revient à un autre acteur (R-DOC-010)");
                figer(d);
                d.setStatut(VALIDE);
                d.setValidePar(hab.moi());
                d.setValideLe(OffsetDateTime.now());
                ls.forEach(s -> { if (s.isARelire()) { s.setARelire(false); s.setSignalement(null); sections.save(s); } });
                evenement(d, null, "VALIDATION", "Document validé ; tableaux référencés figés");
            }
            case "retourner" -> {
                if (!dr.retourner()) throw ApiException.interdit("Le CGestion, la CEP ou le CPROG renvoient un document soumis");
                if (motif == null || motif.isBlank()) throw ApiException.invalide("Motif du retour requis");
                d.setStatut(BROUILLON);
                d.setMotif(motif.trim());
                evenement(d, null, "RETOUR_CORRECTION", motif.trim());
            }
            case "generer" -> {
                if (!dr.generer()) throw ApiException.interdit("Le CPROG génère le recueil des PAP");
                List<Controle> ko = controles(d, ls).stream().filter(x -> !x.satisfait()).toList();
                if (!ko.isEmpty()) throw ApiException.invalide("Génération impossible : " + String.join(" ; ", ko.stream().map(Controle::libelle).toList()));
                d.setStatut(VALIDE);
                d.setValidePar(hab.moi());
                d.setValideLe(OffsetDateTime.now());
                evenement(d, null, "GENERATION", "Recueil généré : présentation générale et PAP validés dans l'ordre des programmes");
            }
            case "transmettre" -> {
                if (!dr.transmettre()) throw ApiException.interdit("Le CPROG transmet le DPPD et le recueil validés au MS PLF");
                d.setStatut(TRANSMIS);
                d.setTransmisLe(OffsetDateTime.now());
                evenement(d, null, "TRANSMISSION", "Transmis à la DPB et au MS PLF (IF-GAR-02) avec l'instantané des données");
                if (RECUEIL.equals(d.getTypeDocument()))
                    for (DocumentGar p : documents.findByCampagneAndTypeDocument(d.getCampagne(), PAP))
                        if (VALIDE.equals(p.getStatut())) {
                            p.setStatut(TRANSMIS);
                            p.setTransmisLe(d.getTransmisLe());
                            documents.save(p);
                            evenement(p, null, "TRANSMISSION", "Transmis avec le recueil des PAP");
                        }
            }
            default -> throw ApiException.invalide("Action inconnue : " + quoi);
        }
        documents.save(d);
        audit.tracer("DOCUMENT_" + quoi.toUpperCase(Locale.ROOT), "DOCUMENT", d.getId(), d.getCode() + " : " + avant + " → " + d.getStatut()
                + (motif != null && !motif.isBlank() ? " ; motif : " + motif.trim() : ""));
        return lire(id);
    }

    // ================================================================ commentaires

    public record CommentaireForm(UUID sectionId, String texte) {}

    @Transactional
    public void commenter(UUID documentId, CommentaireForm f) {
        DocumentGar d = document(documentId);
        if (!visible(d) || !peutCommenter(d)) throw ApiException.interdit("Votre profil ne permet pas de commenter ce document");
        if (f.texte() == null || f.texte().isBlank()) throw ApiException.invalide("Commentaire vide");
        if (f.sectionId() != null && !section(f.sectionId()).getDocumentId().equals(d.getId())) throw ApiException.invalide("Section d'un autre document");
        CommentaireDocument c = new CommentaireDocument();
        c.setDocumentId(d.getId());
        c.setSectionId(f.sectionId());
        c.setAuteurId(hab.moi());
        c.setAuteur(courant.libelle());
        c.setCasquette(casquette(d));
        c.setTexte(f.texte().trim());
        commentaires.save(c);
        audit.tracer("DOCUMENT_COMMENTE", "DOCUMENT", d.getId(), d.getCode());
    }

    @Transactional
    public void traiterCommentaire(UUID commentaireId) {
        CommentaireDocument c = commentaires.findById(commentaireId).orElseThrow(() -> ApiException.introuvable("Commentaire"));
        DocumentGar d = document(c.getDocumentId());
        boolean redacteur = c.getSectionId() != null && hab.moi().equals(section(c.getSectionId()).getRedacteurId());
        if (!redacteur && !hab.moi().equals(c.getAuteurId()) && !droits(d, sections.findByDocumentIdOrderByOrdreAsc(d.getId())).reattribuer())
            throw ApiException.interdit("Le rédacteur de la section ou l'auteur du commentaire le marque traité");
        c.setStatut("TRAITE");
        commentaires.save(c);
    }

    private String casquette(DocumentGar d) {
        Noeud p = programme(d);
        Set<RoleMetier> roles = new LinkedHashSet<>();
        for (Affectation a : affectations.findByUtilisateurId(hab.moi())) {
            if (!a.estActive(LocalDate.now())) continue;
            if (a.getNoeudId() == null || p == null || a.getNoeudId().equals(p.getId())
                    || noeuds.findById(a.getNoeudId()).map(n -> p.getId().equals(n.getParentId())).orElse(false))
                roles.add(a.getRole());
        }
        return roles.stream().map(RoleMetier::name).reduce((a, b) -> a + ", " + b).orElse(null);
    }

    private void evenement(DocumentGar d, SectionDocument s, String evenement, String texte) {
        CommentaireDocument c = new CommentaireDocument();
        c.setDocumentId(d.getId());
        c.setSectionId(s == null ? null : s.getId());
        c.setAuteurId(courant.utilisateurOuNull());
        c.setAuteur(courant.libelle());
        c.setCasquette(c.getAuteurId() == null ? null : casquette(d));
        c.setTexte(texte);
        c.setEvenement(evenement);
        c.setStatut("TRAITE");
        commentaires.save(c);
    }

    // ================================================================ accès

    private void exigerRedaction(DocumentGar d) {
        if (!visible(d)) throw ApiException.interdit("Ce document est hors de votre périmètre");
        if (!phaseRedaction(d)) throw ApiException.conflit("La phase de la campagne " + d.getCampagne()
                + " ne permet plus la rédaction (version initiale ou actualisée uniquement, R-DOC-009)");
        if (!BROUILLON.equals(d.getStatut())) throw ApiException.conflit("Document " + d.getStatut().toLowerCase(Locale.ROOT)
                + " : il n'est plus modifiable par les rédacteurs");
    }

    public DocumentGar document(UUID id) { return documents.findById(id).orElseThrow(() -> ApiException.introuvable("Document")); }

    private SectionDocument section(UUID id) { return sections.findById(id).orElseThrow(() -> ApiException.introuvable("Section")); }

    /** Données d'export : sections (texte nettoyé) et tableaux (vivants ou figés) dans l'ordre du plan. */
    @Transactional
    public DocumentVue pourExport(UUID id) { return lire(id); }

    /** PAP du recueil, dans l'ordre des programmes. */
    @Transactional
    public List<DocumentVue> papsDuRecueil(UUID recueilId) {
        DocumentGar r = document(recueilId);
        return documents.findByCampagneAndTypeDocument(r.getCampagne(), PAP).stream().sorted(Comparator.comparing(DocumentGar::getCode))
                .map(p -> lire(p.getId())).toList();
    }

    @Transactional
    public List<Map<String, Object>> validationsEnAttente() {
        List<Map<String, Object>> l = new ArrayList<>();
        for (DocumentGar d : documents.findAllByOrderByCampagneDesc()) {
            if (!visible(d) || VERROUILLE.equals(d.getStatut())) continue;
            List<SectionDocument> ls = sections.findByDocumentIdOrderByOrdreAsc(d.getId());
            DroitsDocument dr = droits(d, ls);
            if (dr.valider()) l.add(Map.of("type", "DOCUMENT", "id", d.getId(), "code", d.getCode(), "libelle", titre(d, programme(d)),
                    "etape", "Valider (CPROG)", "depuis", d.getSoumisLe() == null ? "" : d.getSoumisLe().toString()));
            for (SectionDocument s : ls)
                if (droits(d, s).integrer()) l.add(Map.of("type", "SECTION", "id", d.getId(), "code", d.getCode() + " § " + s.getNumero(),
                        "libelle", s.getTitre(), "etape", "Intégrer ou renvoyer (RPROG)",
                        "depuis", s.getModifieLe() == null ? "" : s.getModifieLe().toString()));
        }
        return l;
    }
}
