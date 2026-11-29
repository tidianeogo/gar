package sn.seap.resultats;

import org.springframework.web.bind.annotation.*;
import sn.seap.resultats.Vues.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Portail métier : arbre des résultats (vue descendante), détail d'un nœud, vue ascendante. */
@RestController
@RequestMapping("/api")
public class NoeudController {
    private final NoeudService service;

    public NoeudController(NoeudService service) { this.service = service; }

    @GetMapping("/noeuds/racines")
    public List<NoeudVue> racines(@RequestParam(required = false) UUID periodeId) { return service.racines(periodeId); }

    @GetMapping("/noeuds/{id}/enfants")
    public List<NoeudVue> enfants(@PathVariable UUID id, @RequestParam(required = false) UUID periodeId) {
        return service.enfants(id, periodeId);
    }

    @GetMapping("/noeuds/{id}")
    public DetailVue detail(@PathVariable UUID id, @RequestParam(required = false) UUID periodeId) {
        return service.detail(id, periodeId);
    }

    @GetMapping("/noeuds/{id}/historique")
    public List<PointHistorique> historique(@PathVariable UUID id) { return service.historique(id); }

    @GetMapping("/contribution")
    public List<List<MaillonContribution>> contribution(@RequestParam(required = false) UUID periodeId) {
        return service.contribution(periodeId);
    }

    @PostMapping("/noeuds")
    public Map<String, Object> creer(@RequestBody NoeudService.NoeudForm f) {
        Noeud n = service.creer(f);
        return Map.of("id", n.getId(), "code", n.getCode());
    }

    @PatchMapping("/noeuds/{id}")
    public Map<String, Object> modifier(@PathVariable UUID id, @RequestBody NoeudService.NoeudForm f) {
        Noeud n = service.modifier(id, f);
        return Map.of("id", n.getId(), "statut", n.getStatut());
    }

    @DeleteMapping("/noeuds/{id}")
    public void supprimer(@PathVariable UUID id) { service.supprimer(id); }

    public record PhasesForm(List<NoeudService.PhaseForm> phases, String motif) {}

    @PutMapping("/noeuds/{id}/phases")
    public void phases(@PathVariable UUID id, @RequestBody PhasesForm f) { service.planifierPhases(id, f.phases(), f.motif()); }

    @PostMapping("/phases/{phaseId}/jalons")
    public Map<String, Object> ajouterJalon(@PathVariable UUID phaseId, @RequestBody NoeudService.JalonForm f) {
        return Map.of("id", service.ajouterJalon(phaseId, f).getId());
    }

    @PatchMapping("/jalons/{id}")
    public void modifierJalon(@PathVariable UUID id, @RequestBody NoeudService.JalonForm f) { service.modifierJalon(id, f); }

    @DeleteMapping("/jalons/{id}")
    public void supprimerJalon(@PathVariable UUID id) { service.supprimerJalon(id); }

    @PostMapping("/noeuds/{id}/budget")
    public Map<String, Object> ajouterBudget(@PathVariable UUID id, @RequestBody NoeudService.BudgetForm f) {
        return Map.of("id", service.ajouterBudget(id, f).getId());
    }

    @PatchMapping("/budget/{id}")
    public void modifierBudget(@PathVariable UUID id, @RequestBody NoeudService.BudgetForm f) { service.modifierBudget(id, f); }

    @DeleteMapping("/budget/{id}")
    public void supprimerBudget(@PathVariable UUID id) { service.supprimerBudget(id); }
}
