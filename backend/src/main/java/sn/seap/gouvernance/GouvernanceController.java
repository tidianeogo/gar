package sn.seap.gouvernance;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Comités et réunions des nœuds ; suivi de la régularité du périmètre. */
@RestController
@RequestMapping("/api")
public class GouvernanceController {
    private final GouvernanceService service;

    public GouvernanceController(GouvernanceService service) { this.service = service; }

    @GetMapping("/gouvernance/referentiel")
    public GouvernanceService.Referentiel referentiel() { return service.referentiel(); }

    @GetMapping("/gouvernance/suivi")
    public List<GouvernanceService.ComiteVue> suivi(@RequestParam(required = false) UUID periodeId) { return service.suivi(periodeId); }

    @GetMapping("/noeuds/{id}/comites")
    public GouvernanceService.ComitesNoeud comites(@PathVariable UUID id, @RequestParam(required = false) UUID periodeId) {
        return service.comites(id, periodeId);
    }

    @PostMapping("/noeuds/{id}/comites")
    public Map<String, Object> creer(@PathVariable UUID id, @RequestBody GouvernanceService.ComiteForm f) {
        return Map.of("id", service.creerComite(id, f).getId());
    }

    @PatchMapping("/comites/{id}")
    public void modifier(@PathVariable UUID id, @RequestBody GouvernanceService.ComiteForm f) { service.modifierComite(id, f); }

    @PostMapping("/comites/{id}/reunions")
    public Map<String, Object> planifier(@PathVariable UUID id, @RequestBody GouvernanceService.ReunionForm f) {
        return Map.of("id", service.planifierReunion(id, f).getId());
    }

    @PostMapping("/comites/{id}/calendrier")
    public Map<String, Object> calendrier(@PathVariable UUID id) { return Map.of("reunionsPlanifiees", service.genererCalendrier(id)); }

    @PatchMapping("/reunions/{id}")
    public void modifierReunion(@PathVariable UUID id, @RequestBody GouvernanceService.ReunionForm f) { service.modifierReunion(id, f); }

    @DeleteMapping("/reunions/{id}")
    public void supprimerReunion(@PathVariable UUID id) { service.supprimerReunion(id); }

    // ---- paramétrage des types de comités (administrateur fonctionnel)

    @GetMapping("/admin/parametrage/types-comites")
    public List<GouvernanceService.TypeComiteVue> types() { return service.referentiel().types(); }

    @PostMapping("/admin/parametrage/types-comites")
    public GouvernanceService.TypeComiteVue creerType(@RequestBody GouvernanceService.TypeComiteForm f) { return service.enregistrerType(null, f); }

    @PutMapping("/admin/parametrage/types-comites/{id}")
    public GouvernanceService.TypeComiteVue modifierType(@PathVariable UUID id, @RequestBody GouvernanceService.TypeComiteForm f) {
        return service.enregistrerType(id, f);
    }
}
