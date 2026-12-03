package sn.gar.performance;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.util.*;

/**
 * API du module Cadre de performance (chapitre 9 du cahier des charges, préfixe /api/performance) :
 * référentiel (E-01), cadre de mesure des résultats (E-02, E-03), suivi de la performance (E-04) et synthèses (E-00).
 */
@RestController
@RequestMapping("/api/performance")
public class PerformanceController {
    private final ReferentielPerfService referentiel;
    private final CmrService cmr;
    private final SuiviPerfService suivi;
    private final NoeudRepository noeuds;
    private final HabilitationsPerf hab;

    public PerformanceController(ReferentielPerfService referentiel, CmrService cmr, SuiviPerfService suivi,
                                 NoeudRepository noeuds, HabilitationsPerf hab) {
        this.referentiel = referentiel; this.cmr = cmr; this.suivi = suivi; this.noeuds = noeuds; this.hab = hab;
    }

    // ---------------------------------------------------------------- référentiel (E-01)

    @GetMapping("/referentiel")
    public ReferentielPerfService.Referentiel referentiel() { return referentiel.lire(); }

    public record VerrouForm(Integer exercice, boolean verrouille, String motif) {}

    /** Verrouillage du référentiel d'un exercice par la DGB / DPB (PO-PERF-01/02). */
    @PutMapping("/referentiel/verrou")
    public ReferentielPerfService.VerrouVue verrouiller(@RequestBody VerrouForm f) {
        return referentiel.verrouiller(f.exercice() != null ? f.exercice() : java.time.LocalDate.now().getYear(), f.verrouille(), f.motif());
    }

    @PostMapping("/objectifs")
    public Map<String, Object> creerObjectif(@RequestBody ReferentielPerfService.ObjectifForm f) {
        ObjectifPerf o = referentiel.creerObjectif(f);
        return Map.of("id", o.getId(), "code", o.getCode());
    }

    @PatchMapping("/objectifs/{id}")
    public void modifierObjectif(@PathVariable UUID id, @RequestBody ReferentielPerfService.ObjectifForm f) { referentiel.modifierObjectif(id, f); }

    @PostMapping("/resultats")
    public Map<String, Object> creerResultat(@RequestBody ReferentielPerfService.ResultatForm f) {
        ResultatAttendu r = referentiel.creerResultat(f);
        return Map.of("id", r.getId(), "code", r.getCode());
    }

    @PatchMapping("/resultats/{id}")
    public void modifierResultat(@PathVariable UUID id, @RequestBody ReferentielPerfService.ResultatForm f) { referentiel.modifierResultat(id, f); }

    @PostMapping("/indicateurs")
    public Map<String, Object> creerIndicateur(@RequestBody ReferentielPerfService.IndicateurForm f) {
        Indicateur i = referentiel.creerIndicateur(f);
        return Map.of("id", i.getId(), "code", i.getCode());
    }

    @PatchMapping("/indicateurs/{id}")
    public void modifierIndicateur(@PathVariable UUID id, @RequestBody ReferentielPerfService.IndicateurForm f) { referentiel.modifierIndicateur(id, f); }

    /** soumettre, valider, rejeter, retourner, obsolete, reactiver */
    @PostMapping("/{type:objectifs|resultats|indicateurs}/{id}/{action}")
    public void transitionReferentiel(@PathVariable String type, @PathVariable UUID id, @PathVariable String action,
                                      @RequestBody(required = false) ReferentielPerfService.TransitionForm f) {
        referentiel.transition(type, id, action, f == null ? new ReferentielPerfService.TransitionForm(null, null) : f);
    }

    // ---------------------------------------------------------------- CMR (E-02, E-03)

    @GetMapping("/campagnes")
    public List<CmrService.CampagneVue> campagnes() { return cmr.listeCampagnes(); }

    public record PhaseForm(String phase) {}

    @PutMapping("/campagnes/{exercice}/phase")
    public CmrService.CampagneVue phase(@PathVariable int exercice, @RequestBody PhaseForm f) { return cmr.changerPhase(exercice, f.phase()); }

    @GetMapping("/cmr")
    public CmrService.SyntheseCmr syntheseCmr(@RequestParam(required = false) Integer campagne) { return cmr.synthese(campagne); }

    @GetMapping("/cmr/programmes/{id}")
    public CmrService.ProgrammeCmr cmrProgramme(@PathVariable UUID id, @RequestParam(required = false) Integer campagne) {
        return cmr.programme(id, campagne);
    }

    @PutMapping("/cmr/actions/{id}/cibles")
    public void cibles(@PathVariable UUID id, @RequestParam(required = false) Integer campagne, @RequestBody List<CmrService.CibleForm> f) {
        cmr.enregistrerCibles(id, campagne, f);
    }

    @PutMapping("/cmr/actions/{id}/complements")
    public void complements(@PathVariable UUID id, @RequestParam(required = false) Integer campagne, @RequestBody List<CmrService.ComplementForm> f) {
        cmr.enregistrerComplements(id, campagne, f);
    }

    public record MotifForm(String motif) {}

    @PostMapping("/cmr/actions/{id}/{objet:CIBLES|COMPLEMENTS}/{quoi}")
    public CmrService.EtatVue transitionCmr(@PathVariable UUID id, @PathVariable String objet, @PathVariable String quoi,
                                           @RequestParam(required = false) Integer campagne, @RequestBody(required = false) MotifForm f) {
        return cmr.transition(id, objet, quoi, campagne, f == null ? null : f.motif());
    }

    // ---------------------------------------------------------------- suivi (E-04)

    @GetMapping("/suivi/versions")
    public SuiviPerfService.Versions versions(@RequestParam(required = false) Integer exercice) { return suivi.versions(exercice); }

    @PostMapping("/suivi/versions")
    public SuiviPerfService.Ouverture ouvrirVersion(@RequestParam(required = false) Integer exercice) { return suivi.ouvrirVersionSuivante(exercice); }

    @PostMapping("/suivi/versions/cloturer")
    public SuiviPerfService.Ouverture cloturerVersion(@RequestParam(required = false) Integer exercice) { return suivi.cloturerVersion(exercice); }

    @GetMapping("/suivi/programmes/{id}")
    public SuiviPerfService.SuiviProgramme suiviProgramme(@PathVariable UUID id, @RequestParam(required = false) Integer exercice,
                                                         @RequestParam(required = false) Integer version) {
        return suivi.programme(id, exercice, version);
    }

    @PutMapping("/suivi/actions/{id}")
    public SuiviPerfService.ActionSuivi saisirSuivi(@PathVariable UUID id, @RequestParam(required = false) Integer exercice,
                                                   @RequestBody SuiviPerfService.SaisieForm f) {
        return suivi.enregistrer(id, exercice, f);
    }

    @PostMapping("/suivi/actions/{id}/{quoi}")
    public SuiviPerfService.ActionSuivi transitionSuivi(@PathVariable UUID id, @PathVariable String quoi,
                                                       @RequestParam(required = false) Integer exercice,
                                                       @RequestBody(required = false) MotifForm f) {
        return suivi.transition(id, quoi, exercice, f == null ? null : f.motif());
    }

    @GetMapping("/synthese-indicateurs/{programmeId}")
    public SuiviPerfService.SyntheseIndicateurs syntheseIndicateurs(@PathVariable UUID programmeId,
                                                                   @RequestParam(required = false) Integer exercice) {
        return suivi.syntheseIndicateurs(programmeId, exercice);
    }

    // ---------------------------------------------------------------- tableau de bord (E-00)

    public record CompteEtats(int total, int brouillon, int soumis, int valide, int obsolete) {}
    public record SuiviProgrammeResume(UUID id, String code, String libelle, int nbActions, int nbValidees,
                                       int efficaces, int efficientes, int coherentes, int appreciees) {}
    public record TableauBordPerf(Map<String, CompteEtats> referentiel, CmrService.SyntheseCmr cmr,
                                  SuiviPerfService.Versions versions, List<SuiviProgrammeResume> suivi) {}

    @GetMapping("/tableau-de-bord")
    @Transactional
    public TableauBordPerf tableauDeBord(@RequestParam(required = false) Integer exercice) {
        ReferentielPerfService.Referentiel r = referentiel.lire();
        Map<String, CompteEtats> comptes = new LinkedHashMap<>();
        comptes.put("objectifsGeneraux", compter(r.objectifs().stream().filter(o -> "GENERAL".equals(o.type())).toList()));
        comptes.put("objectifsSpecifiques", compter(r.objectifs().stream().filter(o -> "SPECIFIQUE".equals(o.type())).toList()));
        comptes.put("resultats", compter(r.resultats()));
        comptes.put("indicateurs", compter(r.indicateurs()));
        CmrService.SyntheseCmr s = cmr.synthese(null);
        SuiviPerfService.Versions v = suivi.versions(exercice);
        List<SuiviProgrammeResume> res = new ArrayList<>();
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) {
            if (!hab.peutVoir(p)) continue;
            SuiviPerfService.SuiviProgramme sp = suivi.programme(p.getId(), v.exercice(), null);
            int nv = 0, ef = 0, en = 0, co = 0, ap = 0;
            for (SuiviPerfService.ActionSuivi a : sp.actions()) {
                if (a.etat() != null && HabilitationsPerf.VALIDE.equals(a.etat().etat())) nv++;
                // appréciée = au moins un indicateur mesuré sur le trimestre de la version (sinon les trois axes sont « non appréciés »)
                if (a.appreciation() == null || a.appreciation().efficacite().statut() == null) continue;
                ap++;
                if (SuiviPerfService.VERT.equals(a.appreciation().efficacite().statut())) ef++;
                if (SuiviPerfService.VERT.equals(a.appreciation().efficience().statut())) en++;
                if (SuiviPerfService.VERT.equals(a.appreciation().coherence().statut())) co++;
            }
            res.add(new SuiviProgrammeResume(p.getId(), p.getCode(), p.getLibelle(), sp.actions().size(), nv, ef, en, co, ap));
        }
        return new TableauBordPerf(comptes, s, v, res);
    }

    private static CompteEtats compter(List<ReferentielPerfService.ElementVue> l) {
        int b = 0, so = 0, va = 0, ob = 0;
        for (ReferentielPerfService.ElementVue e : l) {
            if ("OBSOLETE".equals(e.statut())) { ob++; continue; }
            switch (e.etat()) {
                case HabilitationsPerf.BROUILLON -> b++;
                case HabilitationsPerf.SOUMIS -> so++;
                default -> va++;
            }
        }
        return new CompteEtats(l.size(), b, so, va, ob);
    }
}
