package sn.gar.travail;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import sn.gar.acces.PerimetreService;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.commun.JournalAudit;
import sn.gar.commun.UtilisateurCourant;
import sn.gar.performance.*;
import sn.gar.redaction.RedactionService;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.time.OffsetDateTime;
import java.util.*;

/**
 * Écrans communs « Travail » (spécification v0.2, B.9.2 et B.9.3) : file des validations en attente de l'utilisateur
 * connecté, toutes casquettes confondues (E-COM-02), et historique des événements du GAR (E-COM-03).
 */
@RestController
@RequestMapping("/api/travail")
public class TravailController {
    private final ReferentielPerfService referentiel;
    private final CmrService cmr;
    private final SuiviPerfService suivi;
    private final RedactionService redaction;
    private final NoeudRepository noeuds;
    private final HabilitationsPerf hab;
    private final AuditService audit;
    private final PerimetreService perimetre;
    private final UtilisateurCourant courant;

    public TravailController(ReferentielPerfService referentiel, CmrService cmr, SuiviPerfService suivi, RedactionService redaction,
                             NoeudRepository noeuds, HabilitationsPerf hab, AuditService audit, PerimetreService perimetre,
                             UtilisateurCourant courant) {
        this.referentiel = referentiel; this.cmr = cmr; this.suivi = suivi; this.redaction = redaction; this.noeuds = noeuds;
        this.hab = hab; this.audit = audit; this.perimetre = perimetre; this.courant = courant;
    }

    /**
     * @param module   PERFORMANCE ou DOCUMENTS
     * @param objet    libellé de l'objet (« Indicateur », « Cibles du CMR »…)
     * @param lien     route du portail où traiter l'élément
     */
    public record Validation(String module, String objet, String code, String libelle, String perimetre, String etape,
                             String etat, OffsetDateTime depuis, String lien) {}

    @GetMapping("/validations")
    @Transactional
    public List<Validation> validations() {
        List<Validation> l = new ArrayList<>();
        ReferentielPerfService.Referentiel r = referentiel.lire();
        List<ReferentielPerfService.ElementVue> elements = new ArrayList<>(r.objectifs());
        elements.addAll(r.resultats());
        elements.addAll(r.indicateurs());
        for (ReferentielPerfService.ElementVue e : elements)
            if (e.droits().valider())
                l.add(new Validation("PERFORMANCE", switch (e.type()) {
                    case "GENERAL" -> "Objectif général";
                    case "SPECIFIQUE" -> "Objectif spécifique";
                    case "RESULTAT" -> "Résultat attendu";
                    default -> "Indicateur";
                }, e.code(), e.libelle(), null, e.prochaineEtape(), e.etat(), null, "/performance/referentiel"));
        CmrService.CampagneVue cv = cmr.synthese(null).campagne();
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) {
            if (!hab.peutVoir(p)) continue;
            CmrService.ProgrammeCmr pc = cmr.programme(p.getId(), cv.exercice());
            for (CmrService.ActionCmr a : pc.actions()) {
                if (a.droits().validerCibles())
                    l.add(new Validation("PERFORMANCE", "Cibles du CMR " + cv.exercice(), a.code(), a.libelle(), "Programme " + p.getCode(),
                            a.cibles().prochaineEtape(), a.cibles().etat(), a.cibles().soumisLe(), "/performance/cmr/" + p.getId()));
                if (a.droits().validerComplements())
                    l.add(new Validation("PERFORMANCE", "Compléments des indicateurs", a.code(), a.libelle(), "Programme " + p.getCode(),
                            a.complements().prochaineEtape(), a.complements().etat(), a.complements().soumisLe(), "/performance/cmr/" + p.getId()));
            }
            SuiviPerfService.SuiviProgramme sp = suivi.programme(p.getId(), null, null);
            for (SuiviPerfService.ActionSuivi a : sp.actions())
                if (a.peutValider() && a.etat() != null)
                    l.add(new Validation("PERFORMANCE", "Suivi " + (sp.version() == null ? "" : "V" + sp.version().numero()) + " " + sp.exercice(),
                            a.code(), a.libelle(), "Programme " + p.getCode(), a.etat().prochaineEtape(), a.etat().etat(), a.etat().soumisLe(),
                            "/performance/suivi?programme=" + p.getId()));
        }
        for (Map<String, Object> m : redaction.validationsEnAttente())
            l.add(new Validation("DOCUMENTS", "SECTION".equals(m.get("type")) ? "Section action" : "Document", (String) m.get("code"),
                    (String) m.get("libelle"), null, (String) m.get("etape"), null,
                    m.get("depuis") == null || m.get("depuis").toString().isEmpty() ? null : OffsetDateTime.parse(m.get("depuis").toString()),
                    "/documents/" + m.get("id")));
        return l;
    }

    public record Evenement(Long id, OffsetDateTime horodatage, String acteur, String action, String objetType, String objetId,
                            String details) {}

    private static final Set<String> OBJETS_GAR = Set.of("OBJECTIF_PERF", "RESULTAT_ATTENDU", "INDICATEUR", "ACTION", "CAMPAGNE_CMR",
            "VERSION_SUIVI", "DOCUMENT", "SECTION_DOCUMENT", "GABARIT", "REFERENTIEL", "PARAMETRE");

    /** E-COM-03 : événements tracés du GAR (R-PERF-014), filtrables par type d'objet et par texte. */
    @GetMapping("/historique")
    @Transactional(readOnly = true)
    public List<Evenement> historique(@RequestParam(required = false) String objet, @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "300") int n) {
        if (perimetre.affectationsActives(courant.id()).isEmpty() && !courant.rolesRealm().contains("AUDITEUR"))
            throw ApiException.interdit("L'historique est réservé aux profils du ministère");
        String texte = q == null ? null : q.toLowerCase(Locale.ROOT);
        List<Evenement> l = new ArrayList<>();
        for (JournalAudit j : audit.derniers(Math.min(Math.max(n, 1), 1000) * 3)) {
            if (j.getObjetType() == null || !OBJETS_GAR.contains(j.getObjetType())) continue;
            if (objet != null && !objet.isBlank() && !objet.equals(j.getObjetType())) continue;
            if (texte != null && !texte.isBlank() && !(String.valueOf(j.getDetails()) + " " + j.getAction() + " " + j.getActeur())
                    .toLowerCase(Locale.ROOT).contains(texte)) continue;
            l.add(new Evenement(j.getId(), j.getHorodatage(), j.getActeur(), j.getAction(), j.getObjetType(), j.getObjetId(), j.getDetails()));
            if (l.size() >= n) break;
        }
        return l;
    }
}
