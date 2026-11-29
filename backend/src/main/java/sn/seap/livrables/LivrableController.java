package sn.seap.livrables;

import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** Livrables d'un nœud (définition, soumission, validation) et suivi du périmètre. */
@RestController
@RequestMapping("/api")
public class LivrableController {
    private final LivrableService service;

    public LivrableController(LivrableService service) { this.service = service; }

    @GetMapping("/noeuds/{id}/livrables")
    public LivrableService.LivrablesNoeud liste(@PathVariable UUID id) { return service.liste(id); }

    @PostMapping("/noeuds/{id}/livrables")
    public Map<String, Object> creer(@PathVariable UUID id, @RequestBody LivrableService.LivrableForm f) {
        return Map.of("id", service.creer(id, f).getId());
    }

    @PatchMapping("/livrables/{id}")
    public void modifier(@PathVariable UUID id, @RequestBody LivrableService.LivrableForm f) { service.modifier(id, f); }

    @DeleteMapping("/livrables/{id}")
    public void supprimer(@PathVariable UUID id) { service.supprimer(id); }

    @PostMapping("/livrables/{id}/soumettre")
    public LivrableService.LivrableVue soumettre(@PathVariable UUID id) { return service.soumettre(id); }

    public record DecisionForm(String decision, String motif) {}

    @PostMapping("/livrables/{id}/decision")
    public LivrableService.LivrableVue decider(@PathVariable UUID id, @RequestBody DecisionForm f) {
        return service.decider(id, f.decision(), f.motif());
    }

    @GetMapping("/livrables/suivi")
    public LivrableService.SuiviLivrables suivi() { return service.suivi(); }
}
