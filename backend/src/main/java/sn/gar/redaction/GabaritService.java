package sn.gar.redaction;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.gar.acces.RoleMetier;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.performance.HabilitationsPerf;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Gabarits des documents (spécification v0.2, B.10.1, CG-DOC-01, CIR-10, écran E-ADM-01) : la DPB crée une version,
 * en définit les sections, puis l'active ; un gabarit actif n'est plus modifiable (R-DOC-002) et les documents
 * déjà ouverts restent attachés à leur version. Les gabarits proposés en C.6.3 et C.7.3 sont installés à la
 * première utilisation (plans à confronter aux modèles officiels, PO-DOC-01).
 */
@Service
public class GabaritService {
    public static final List<String> TYPES = List.of("DPPD", "PAP", "RECUEIL_PAP");
    public static final Set<String> NATURES = Set.of("TEXTE", "TABLEAU", "MIXTE");
    public static final Set<String> REPETITIONS = Set.of("AUCUNE", "PAR_ACTION", "PAR_PROGRAMME");

    private final GabaritRepository gabarits;
    private final SectionGabaritRepository sections;
    private final HabilitationsPerf hab;
    private final AuditService audit;

    public GabaritService(GabaritRepository gabarits, SectionGabaritRepository sections, HabilitationsPerf hab, AuditService audit) {
        this.gabarits = gabarits; this.sections = sections; this.hab = hab; this.audit = audit;
    }

    private record S(String numero, String titre, String nature, String repetition, String profil, String tableaux, String consigne) {}

    private static final Map<String, List<S>> PROPOSES = Map.of(
            "DPPD", List.of(
                    new S("1", "Présentation du ministère et de ses missions", "TEXTE", "AUCUNE", "CEP",
                            null, "Présenter les missions, l'organisation et le périmètre du ministère."),
                    new S("2", "Stratégie sectorielle et objectifs généraux", "MIXTE", "AUCUNE", "CEP", "CMR-01:niveau=MINISTERE",
                            "Exposer la stratégie sectorielle et son articulation avec les axes du PND ; les objectifs généraux sont repris du référentiel."),
                    new S("3", "Présentation des programmes", "TEXTE", "PAR_PROGRAMME", "RPROG", null,
                            "Une sous-section par programme : finalité, responsable, actions."),
                    new S("4", "Programmation pluriannuelle des crédits", "MIXTE", "AUCUNE", "RFIM_DAGE", "CRE-T11,CAD-ENV",
                            "Commenter la ventilation N+1 à N+3 par programme et son rapprochement avec les enveloppes notifiées."),
                    new S("5", "Cadre de performance pluriannuel", "TABLEAU", "AUCUNE", "CG", "CMR-01", null),
                    new S("6", "Emplois et effectifs", "MIXTE", "AUCUNE", "RFIM_DAGE", "EMP-01",
                            "Présenter l'évolution des emplois et effectifs du ministère.")),
            "PAP", List.of(
                    new S("1", "Présentation du programme", "TEXTE", "AUCUNE", "RPROG", null,
                            "Périmètre, responsable de programme, actions et services concernés."),
                    new S("2", "Stratégie et objectifs du programme", "TEXTE", "AUCUNE", "RPROG", null,
                            "Présenter la stratégie du programme et ses objectifs spécifiques (avec la CEP)."),
                    new S("3", "Cadre de performance", "MIXTE", "AUCUNE", "RPROG", "CMR-01,CMR-02",
                            "Commenter les cibles retenues au regard de la situation de référence."),
                    new S("4", "Présentation des actions", "TEXTE", "PAR_ACTION", "RACTION", null,
                            "Une sous-section par action : contenu, activités principales, résultats attendus."),
                    new S("5", "Crédits du programme", "MIXTE", "AUCUNE", "RPROG", "CRE-M212",
                            "Présenter l'évolution des crédits du programme par action."),
                    new S("6", "Justification des évolutions de crédits", "MIXTE", "AUCUNE", "RPROG", "CRE-M213",
                            "Justifier les variations significatives entre N et N+1."),
                    new S("7", "Échéancier des crédits de paiement", "MIXTE", "AUCUNE", "RPROG", "CRE-T23", null),
                    new S("8", "Emplois", "MIXTE", "AUCUNE", "RFIM_DAGE", "EMP-01", null),
                    new S("9", "Annexes", "TABLEAU", "AUCUNE", null, "CRE-M2121", null)),
            "RECUEIL_PAP", List.of(
                    new S("1", "Présentation générale du ministère", "TEXTE", "AUCUNE", "CEP", null,
                            "Présentation générale placée en tête du recueil, avant les PAP des programmes.")));

    /** Installe la version 1 des gabarits proposés quand un type n'en a aucun. */
    @Transactional
    public void initialiser() {
        for (String t : TYPES) {
            if (!gabarits.findByTypeDocumentOrderByVersionDesc(t).isEmpty()) continue;
            Gabarit g = new Gabarit();
            g.setTypeDocument(t);
            g.setVersion(1);
            g.setCampagneDebut(LocalDate.now().getYear());
            g.setCode("GAB-" + t.replace("_", "-") + "-V1");
            g.setStatut("ACTIF");
            g.setActiveLe(OffsetDateTime.now());
            gabarits.save(g);
            int o = 1;
            for (S s : PROPOSES.get(t)) {
                SectionGabarit x = new SectionGabarit();
                x.setGabaritId(g.getId());
                x.setOrdre(o++);
                x.setNumero(s.numero());
                x.setTitre(s.titre());
                x.setNature(s.nature());
                x.setRepetition(s.repetition());
                x.setProfilRedacteur(s.profil());
                x.setTableauxPredefinis(s.tableaux());
                x.setConsigne(s.consigne());
                x.setObligatoire(!"9".equals(s.numero()));
                sections.save(x);
            }
        }
    }

    public Gabarit actif(String type) {
        initialiser();
        return gabarits.findFirstByTypeDocumentAndStatut(type, "ACTIF")
                .orElseThrow(() -> ApiException.conflit("Aucun gabarit actif pour le type " + type));
    }

    // ================================================================ vues

    public record SectionVue(UUID id, int ordre, String numero, String titre, String nature, boolean obligatoire, String repetition,
                             String profilRedacteur, String profilLibelle, List<String> tableaux, String consigne) {}
    public record GabaritVue(UUID id, String code, String typeDocument, int version, int campagneDebut, String statut,
                             OffsetDateTime activeLe, List<SectionVue> sections) {}
    public record Gabarits(List<GabaritVue> gabarits, List<CatalogueTableaux.Entree> catalogue, boolean peutParametrer,
                           List<Map<String, String>> profils) {}

    @Transactional
    public Gabarits lister() {
        initialiser();
        List<Map<String, String>> profils = new ArrayList<>();
        for (RoleMetier r : List.of(RoleMetier.CEP, RoleMetier.CG, RoleMetier.RPROG, RoleMetier.RACTION, RoleMetier.RFIM_DAGE, RoleMetier.CPROG))
            profils.add(Map.of("code", r.name(), "libelle", r.getLibelle()));
        return new Gabarits(gabarits.findAllByOrderByTypeDocumentAscVersionDesc().stream().map(this::vue).toList(),
                CatalogueTableaux.CATALOGUE, peutParametrer(), profils);
    }

    public GabaritVue vue(Gabarit g) {
        return new GabaritVue(g.getId(), g.getCode(), g.getTypeDocument(), g.getVersion(), g.getCampagneDebut(), g.getStatut(),
                g.getActiveLe(), sections.findByGabaritIdOrderByOrdreAsc(g.getId()).stream().map(GabaritService::vue).toList());
    }

    static SectionVue vue(SectionGabarit s) {
        return new SectionVue(s.getId(), s.getOrdre(), s.getNumero(), s.getTitre(), s.getNature(), s.isObligatoire(), s.getRepetition(),
                s.getProfilRedacteur(), libelleProfil(s.getProfilRedacteur()), tableaux(s.getTableauxPredefinis()).stream()
                .map(t -> t.split(":")[0]).toList(), s.getConsigne());
    }

    static String libelleProfil(String p) {
        if (p == null) return "—";
        try { return RoleMetier.valueOf(p).getLibelle(); } catch (IllegalArgumentException e) { return p; }
    }

    /** Codes du catalogue (avec paramètres éventuels « CODE:cle=valeur;cle=valeur »). */
    static List<String> tableaux(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    private boolean peutParametrer() { return hab.peutGlobal(Permission.PARAMETRER_GABARITS); }

    private void exigerDpb() {
        if (!peutParametrer()) throw ApiException.interdit("Les gabarits sont paramétrés par la DPB");
    }

    // ================================================================ écriture (DPB)

    /** Nouvelle version d'un type, en brouillon, par duplication de la dernière version. */
    @Transactional
    public GabaritVue nouvelleVersion(String type) {
        exigerDpb();
        if (!TYPES.contains(type)) throw ApiException.invalide("Type de document : " + TYPES);
        initialiser();
        List<Gabarit> l = gabarits.findByTypeDocumentOrderByVersionDesc(type);
        if (l.stream().anyMatch(g -> "BROUILLON".equals(g.getStatut())))
            throw ApiException.conflit("Une version en brouillon existe déjà pour ce type : modifiez-la ou activez-la");
        Gabarit dernier = l.get(0);
        Gabarit g = new Gabarit();
        g.setTypeDocument(type);
        g.setVersion(dernier.getVersion() + 1);
        g.setCampagneDebut(Math.max(dernier.getCampagneDebut(), LocalDate.now().getYear()));
        g.setCode("GAB-" + type.replace("_", "-") + "-V" + g.getVersion());
        gabarits.save(g);
        for (SectionGabarit s : sections.findByGabaritIdOrderByOrdreAsc(dernier.getId())) {
            SectionGabarit x = new SectionGabarit();
            x.setGabaritId(g.getId());
            copier(s, x);
            sections.save(x);
        }
        audit.tracer("GABARIT_CREE", "GABARIT", g.getId(), g.getCode() + " (à partir de " + dernier.getCode() + ")");
        return vue(g);
    }

    private static void copier(SectionGabarit s, SectionGabarit x) {
        x.setOrdre(s.getOrdre()); x.setNumero(s.getNumero()); x.setTitre(s.getTitre()); x.setNature(s.getNature());
        x.setObligatoire(s.isObligatoire()); x.setRepetition(s.getRepetition()); x.setProfilRedacteur(s.getProfilRedacteur());
        x.setTableauxPredefinis(s.getTableauxPredefinis()); x.setConsigne(s.getConsigne());
    }

    public record SectionForm(String numero, String titre, String nature, Boolean obligatoire, String repetition,
                              String profilRedacteur, List<String> tableaux, String consigne) {}

    /** Remplace les sections d'un gabarit en brouillon (l'ordre est celui de la liste). */
    @Transactional
    public GabaritVue modifierSections(UUID id, Integer campagneDebut, List<SectionForm> f) {
        exigerDpb();
        Gabarit g = gabarit(id);
        if (!"BROUILLON".equals(g.getStatut())) throw ApiException.conflit("Gabarit actif : modification impossible, créez une nouvelle version");
        if (f == null || f.isEmpty()) throw ApiException.invalide("Un gabarit a au moins une section");
        if (campagneDebut != null) g.setCampagneDebut(campagneDebut);
        sections.deleteAll(sections.findByGabaritIdOrderByOrdreAsc(g.getId()));
        sections.flush();
        int o = 1;
        for (SectionForm s : f) {
            if (s.titre() == null || s.titre().isBlank()) throw ApiException.invalide("Titre de section requis");
            if (s.titre().length() > 150) throw ApiException.invalide("Titre limité à 150 caractères");
            String nature = s.nature() == null ? "TEXTE" : s.nature();
            if (!NATURES.contains(nature)) throw ApiException.invalide("Nature : TEXTE, TABLEAU ou MIXTE");
            String rep = s.repetition() == null ? "AUCUNE" : s.repetition();
            if (!REPETITIONS.contains(rep)) throw ApiException.invalide("Répétition : AUCUNE, PAR_ACTION ou PAR_PROGRAMME");
            if (s.profilRedacteur() != null && !s.profilRedacteur().isBlank()) {
                try { RoleMetier.valueOf(s.profilRedacteur()); } catch (IllegalArgumentException e) { throw ApiException.invalide("Profil inconnu : " + s.profilRedacteur()); }
            }
            List<String> tabs = s.tableaux() == null ? List.of() : s.tableaux();
            for (String t : tabs)
                if (CatalogueTableaux.entree(t.split(":")[0]).isEmpty()) throw ApiException.invalide("Tableau absent du catalogue : " + t);
            if ("TEXTE".equals(nature) && !tabs.isEmpty()) throw ApiException.invalide("Une section de nature TEXTE ne contient pas de tableau");
            SectionGabarit x = new SectionGabarit();
            x.setGabaritId(g.getId());
            x.setOrdre(o++);
            x.setNumero(s.numero() == null || s.numero().isBlank() ? String.valueOf(o - 1) : s.numero().trim());
            x.setTitre(s.titre().trim());
            x.setNature(nature);
            x.setObligatoire(s.obligatoire() == null || s.obligatoire());
            x.setRepetition(rep);
            x.setProfilRedacteur(s.profilRedacteur() == null || s.profilRedacteur().isBlank() ? null : s.profilRedacteur());
            x.setTableauxPredefinis(tabs.isEmpty() ? null : String.join(",", tabs));
            x.setConsigne(s.consigne());
            sections.save(x);
        }
        gabarits.save(g);
        audit.tracer("GABARIT_MODIFIE", "GABARIT", g.getId(), g.getCode() + " : " + f.size() + " section(s)");
        return vue(g);
    }

    /** Active une version : la version active précédente est retirée, les documents ouverts gardent la leur. */
    @Transactional
    public GabaritVue activer(UUID id) {
        exigerDpb();
        Gabarit g = gabarit(id);
        if (!"BROUILLON".equals(g.getStatut())) throw ApiException.conflit("Seul un gabarit en brouillon s'active");
        gabarits.findFirstByTypeDocumentAndStatut(g.getTypeDocument(), "ACTIF").ifPresent(a -> {
            a.setStatut("RETIRE");
            gabarits.save(a);
        });
        g.setStatut("ACTIF");
        g.setActiveLe(OffsetDateTime.now());
        gabarits.save(g);
        audit.tracer("GABARIT_ACTIVE", "GABARIT", g.getId(), g.getCode() + " pour la campagne " + g.getCampagneDebut());
        return vue(g);
    }

    public Gabarit gabarit(UUID id) { return gabarits.findById(id).orElseThrow(() -> ApiException.introuvable("Gabarit")); }

    public List<SectionGabarit> sections(UUID gabaritId) { return sections.findByGabaritIdOrderByOrdreAsc(gabaritId); }
}
