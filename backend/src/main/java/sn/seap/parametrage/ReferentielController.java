package sn.seap.parametrage;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.seap.acces.UniteOrgRepository;

import java.util.List;

/** Référentiels en lecture pour le portail métier (modèles de phasage actifs, unités organisationnelles). */
@RestController
@RequestMapping("/api/referentiel")
public class ReferentielController {
    private final ModelePhasageRepository modeles;
    private final ParametrageController parametrage;
    private final UniteOrgRepository unites;

    public ReferentielController(ModelePhasageRepository modeles, ParametrageController parametrage, UniteOrgRepository unites) {
        this.modeles = modeles;
        this.parametrage = parametrage;
        this.unites = unites;
    }

    @GetMapping("/modeles")
    @Transactional(readOnly = true)
    public List<ParametrageController.ModeleVue> modeles() {
        return modeles.findAllByOrderByLibelleAsc().stream().filter(ModelePhasage::isActif).map(parametrage::vue).toList();
    }

    public record UniteRef(java.util.UUID id, java.util.UUID parentId, String code, String libelle) {}

    @GetMapping("/unites")
    @Transactional(readOnly = true)
    public List<UniteRef> unites() {
        return unites.findAllByOrderByCheminAsc().stream().map(u -> new UniteRef(u.getId(), u.getParentId(), u.getCode(), u.getLibelle())).toList();
    }
}
