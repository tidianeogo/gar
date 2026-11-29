package sn.seap.calcul;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class TableauBordController {
    private final TableauBordService service;

    public TableauBordController(TableauBordService service) { this.service = service; }

    @GetMapping("/tableau-de-bord")
    public TableauBordService.Synthese synthese(@RequestParam(required = false) UUID noeudId,
                                                @RequestParam(required = false) UUID periodeId) {
        return service.synthese(noeudId, periodeId);
    }

    @GetMapping("/alertes")
    public List<TableauBordService.AlerteVue> alertes(@RequestParam(required = false) UUID periodeId) {
        return service.alertesPerimetre(periodeId);
    }

    public record TraitementForm(String statut, String commentaire) {}

    @PatchMapping("/alertes/{id}")
    public void traiter(@PathVariable UUID id, @RequestBody TraitementForm f) { service.traiterAlerte(id, f.statut(), f.commentaire()); }

    @GetMapping("/correlation")
    public List<TableauBordService.PointCorrelation> correlation(@RequestParam(required = false) UUID periodeId) {
        return service.correlation(periodeId);
    }
}
