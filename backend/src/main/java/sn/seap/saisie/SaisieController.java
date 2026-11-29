package sn.seap.saisie;

import org.springframework.web.bind.annotation.*;
import sn.seap.saisie.SaisieVues.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class SaisieController {
    private final SaisieService service;

    public SaisieController(SaisieService service) { this.service = service; }

    @GetMapping("/saisies/taches")
    public List<Tache> taches(@RequestParam(required = false) UUID periodeId) { return service.mesTaches(periodeId); }

    @GetMapping("/saisies/avancement")
    public AvancementVue avancement(@RequestParam UUID noeudId, @RequestParam(required = false) UUID periodeId) {
        return service.avancement(noeudId, periodeId);
    }

    @PutMapping("/saisies/avancement")
    public AvancementVue enregistrerAvancement(@RequestBody SaisieService.AvancementForm f) { return service.enregistrerAvancement(f); }

    @PostMapping("/saisies/avancement/{id}/soumettre")
    public AvancementVue soumettreAvancement(@PathVariable UUID id) { return service.soumettreAvancement(id); }

    @GetMapping("/saisies/decaissement")
    public DecaissementsVue decaissements(@RequestParam UUID noeudId, @RequestParam(required = false) UUID periodeId) {
        return service.decaissements(noeudId, periodeId);
    }

    @PutMapping("/saisies/decaissement")
    public DecaissementsVue enregistrerDecaissement(@RequestBody SaisieService.DecaissementForm f) { return service.enregistrerDecaissement(f); }

    @PostMapping("/saisies/decaissement/{id}/soumettre")
    public DecaissementsVue soumettreDecaissement(@PathVariable UUID id) { return service.soumettreDecaissement(id); }

    @DeleteMapping("/saisies/decaissement/{id}")
    public void supprimerDecaissement(@PathVariable UUID id) { service.supprimerDecaissement(id); }

    @GetMapping("/validations")
    public List<AValider> aValider(@RequestParam(required = false) UUID periodeId) { return service.aValider(periodeId); }

    @PostMapping("/validations")
    public void decider(@RequestBody SaisieService.DecisionForm f) { service.decider(f); }

    public record ContestationForm(String objetType, UUID objetId, String motif) {}

    @PostMapping("/contestations")
    public Map<String, String> contester(@RequestBody ContestationForm f) {
        service.contester(f.objetType(), f.objetId(), f.motif());
        return Map.of("statut", "CONTESTEE");
    }
}
