package sn.seap.parametrage;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import sn.seap.acces.Incompatibilite;
import sn.seap.acces.IncompatibiliteRepository;
import sn.seap.acces.RoleMetier;
import sn.seap.calcul.ConsolidationService;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.util.*;

/** Module « Administration fonctionnelle » (rôle de realm ADMIN_FONCTIONNEL). Ne crée pas de comptes, ne saisit pas. */
@RestController
@RequestMapping("/api/admin/parametrage")
public class ParametrageController {
    private final NiveauRepository niveaux;
    private final ModelePhasageRepository modeles;
    private final PhaseModeleRepository phasesModele;
    private final ParametreService parametres;
    private final PeriodeRepository periodes;
    private final PeriodeService periodeService;
    private final IncompatibiliteRepository incompatibilites;
    private final NoeudRepository noeuds;
    private final ConsolidationService consolidation;
    private final AuditService audit;
    private final sn.seap.saisie.SaisieService saisies;

    public ParametrageController(sn.seap.saisie.SaisieService saisies, NiveauRepository niveaux, ModelePhasageRepository modeles, PhaseModeleRepository phasesModele,
                                 ParametreService parametres, PeriodeRepository periodes, PeriodeService periodeService,
                                 IncompatibiliteRepository incompatibilites, NoeudRepository noeuds,
                                 ConsolidationService consolidation, AuditService audit) {
        this.niveaux = niveaux; this.modeles = modeles; this.phasesModele = phasesModele; this.parametres = parametres;
        this.periodes = periodes; this.periodeService = periodeService; this.incompatibilites = incompatibilites;
        this.noeuds = noeuds; this.consolidation = consolidation; this.audit = audit; this.saisies = saisies;
    }

    // ---------------------------------------------------------------- niveaux
    public record NiveauVue(UUID id, int rang, String code, String libelle, String libellePluriel, boolean porteSaisie, boolean utilise) {}

    @GetMapping("/niveaux")
    @Transactional(readOnly = true)
    public List<NiveauVue> niveaux() {
        return niveaux.findAllByOrderByRangAsc().stream().map(n -> new NiveauVue(n.getId(), n.getRang(), n.getCode(),
                n.getLibelle(), n.getLibellePluriel(), n.isPorteSaisie(), noeuds.existsByNiveauId(n.getId()))).toList();
    }

    public record NiveauForm(@NotBlank String code, @NotBlank String libelle, @NotBlank String libellePluriel) {}

    @PutMapping("/niveaux/{id}")
    @Transactional
    public Niveau renommerNiveau(@PathVariable UUID id, @Valid @RequestBody NiveauForm f) {
        Niveau n = niveaux.findById(id).orElseThrow(() -> ApiException.introuvable("Niveau"));
        audit.tracer("NIVEAU_RENOMME", "NIVEAU", id, n.getLibelle() + " → " + f.libelle());
        n.setCode(f.code().toUpperCase());
        n.setLibelle(f.libelle());
        n.setLibellePluriel(f.libellePluriel());
        return niveaux.save(n);
    }

    /** Ajoute un niveau sous le niveau le plus bas ; il devient le niveau de saisie. Interdit si l'arbre est déjà utilisé. */
    @PostMapping("/niveaux")
    @Transactional
    public Niveau ajouterNiveau(@Valid @RequestBody NiveauForm f) {
        if (noeuds.count() > 0) throw ApiException.conflit("L'arbre des résultats contient déjà des nœuds : la structure des niveaux est figée");
        List<Niveau> tous = niveaux.findAllByOrderByRangAsc();
        if (tous.size() >= 6) throw ApiException.invalide("Six niveaux au maximum");
        tous.forEach(n -> { n.setPorteSaisie(false); niveaux.save(n); });
        Niveau n = new Niveau();
        n.setRang(tous.size() + 1);
        n.setCode(f.code().toUpperCase());
        n.setLibelle(f.libelle());
        n.setLibellePluriel(f.libellePluriel());
        n.setPorteSaisie(true);
        audit.tracer("NIVEAU_AJOUTE", "NIVEAU", n.getRang(), f.libelle());
        return niveaux.save(n);
    }

    @DeleteMapping("/niveaux/{id}")
    @Transactional
    public void supprimerNiveau(@PathVariable UUID id) {
        if (noeuds.count() > 0) throw ApiException.conflit("L'arbre des résultats contient déjà des nœuds : la structure des niveaux est figée");
        List<Niveau> tous = niveaux.findAllByOrderByRangAsc();
        if (tous.size() <= 1) throw ApiException.invalide("Au moins un niveau est requis");
        Niveau dernier = tous.get(tous.size() - 1);
        if (!dernier.getId().equals(id)) throw ApiException.invalide("Seul le niveau le plus bas peut être supprimé");
        niveaux.delete(dernier);
        Niveau nouveau = tous.get(tous.size() - 2);
        nouveau.setPorteSaisie(true);
        niveaux.save(nouveau);
        audit.tracer("NIVEAU_SUPPRIME", "NIVEAU", id, dernier.getLibelle());
    }

    // ---------------------------------------------------------------- modèles de phasage
    public record PhaseVue(UUID id, int rang, String etape, String code, String libelle, BigDecimal poids) {}
    public record ModeleVue(UUID id, String code, String libelle, boolean actif, List<PhaseVue> phases) {}

    @GetMapping("/modeles")
    @Transactional(readOnly = true)
    public List<ModeleVue> modeles() {
        return modeles.findAllByOrderByLibelleAsc().stream().map(this::vue).toList();
    }

    public ModeleVue vue(ModelePhasage m) {
        return new ModeleVue(m.getId(), m.getCode(), m.getLibelle(), m.isActif(),
                phasesModele.findByModeleIdOrderByRangAsc(m.getId()).stream().map(p -> new PhaseVue(p.getId(), p.getRang(),
                        p.getEtape(), p.getCode(), p.getLibelle(), p.getPoidsDefaut())).toList());
    }

    public record PhaseForm(@NotBlank String code, @NotBlank String etape, @NotBlank String libelle,
                            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal poids) {}
    public record ModeleForm(@NotBlank String code, @NotBlank String libelle, Boolean actif, @NotEmpty List<@Valid PhaseForm> phases) {}

    @PostMapping("/modeles")
    @Transactional
    public ModeleVue creerModele(@Valid @RequestBody ModeleForm f) {
        if (modeles.findByCode(f.code().toUpperCase()).isPresent()) throw ApiException.conflit("Ce code de modèle existe déjà");
        ModelePhasage m = new ModelePhasage();
        return enregistrerModele(m, f);
    }

    @PutMapping("/modeles/{id}")
    @Transactional
    public ModeleVue modifierModele(@PathVariable UUID id, @Valid @RequestBody ModeleForm f) {
        ModelePhasage m = modeles.findById(id).orElseThrow(() -> ApiException.introuvable("Modèle"));
        phasesModele.deleteByModeleId(id);
        phasesModele.flush();
        return enregistrerModele(m, f);
    }

    private ModeleVue enregistrerModele(ModelePhasage m, ModeleForm f) {
        BigDecimal somme = f.phases().stream().map(PhaseForm::poids).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (somme.compareTo(BigDecimal.valueOf(100)) != 0)
            throw ApiException.invalide("La somme des poids doit faire 100 % (actuellement " + somme.stripTrailingZeros().toPlainString() + " %)");
        m.setCode(f.code().toUpperCase());
        m.setLibelle(f.libelle());
        m.setActif(f.actif() == null || f.actif());
        m = modeles.save(m);
        int rang = 1;
        for (PhaseForm pf : f.phases()) {
            PhaseModele p = new PhaseModele();
            p.setModeleId(m.getId());
            p.setRang(rang++);
            p.setEtape(pf.etape());
            p.setCode(pf.code());
            p.setLibelle(pf.libelle());
            p.setPoidsDefaut(pf.poids());
            phasesModele.save(p);
        }
        audit.tracer("MODELE_PHASAGE_ENREGISTRE", "MODELE_PHASAGE", m.getId(), m.getLibelle());
        return vue(m);
    }

    // ---------------------------------------------------------------- paramètres
    @GetMapping("/parametres")
    public List<ParametreService.ParametreVue> parametres() { return parametres.lister(); }

    public record ValeurForm(@NotNull String valeur) {}

    @PutMapping("/parametres/{cle}")
    public List<ParametreService.ParametreVue> modifierParametre(@PathVariable String cle, @Valid @RequestBody ValeurForm f) {
        parametres.modifier(cle, f.valeur());
        return parametres.lister();
    }

    // ---------------------------------------------------------------- périodes
    @GetMapping("/periodes")
    public List<Periode> periodes() { return periodes.findAllByOrderByDebutAsc(); }

    public record GenerationForm(@Min(2000) @Max(2100) int annee, String periodicite, Integer joursLimite) {}

    @PostMapping("/periodes/generer")
    public List<Periode> generer(@Valid @RequestBody GenerationForm f) {
        String per = f.periodicite() != null ? f.periodicite() : parametres.texte(ParametresParDefaut.PERIODICITE);
        return periodeService.generer(f.annee(), per, f.joursLimite() == null ? 15 : f.joursLimite());
    }

    public record StatutForm(@NotBlank String statut) {}

    @PatchMapping("/periodes/{id}")
    @Transactional
    public Periode statutPeriode(@PathVariable UUID id, @Valid @RequestBody StatutForm f) {
        Periode p = periodeService.changerStatut(id, f.statut());
        if ("CLOTUREE".equals(f.statut())) saisies.figer(id);
        return p;
    }

    @PostMapping("/periodes/{id}/recalcul")
    public Map<String, Object> recalcul(@PathVariable UUID id) {
        int n = consolidation.recalculerTout(id);
        return Map.of("noeudsRecalcules", n);
    }

    // ---------------------------------------------------------------- incompatibilités
    @GetMapping("/incompatibilites")
    public List<Incompatibilite> incompatibilites() { return incompatibilites.findAll(); }

    public record IncompatibiliteForm(@NotNull RoleMetier roleA, @NotNull RoleMetier roleB,
                                      @Pattern(regexp = "MEME_NOEUD|GLOBAL") String portee, String motif) {}

    @PostMapping("/incompatibilites")
    @Transactional
    public Incompatibilite ajouterIncompatibilite(@Valid @RequestBody IncompatibiliteForm f) {
        if (f.roleA() == f.roleB()) throw ApiException.invalide("Choisissez deux rôles différents");
        Incompatibilite i = new Incompatibilite();
        i.setRoleA(f.roleA());
        i.setRoleB(f.roleB());
        i.setPortee(f.portee() == null ? "MEME_NOEUD" : f.portee());
        i.setMotif(f.motif());
        audit.tracer("INCOMPATIBILITE_AJOUTEE", "INCOMPATIBILITE", null, f.roleA() + "/" + f.roleB() + " " + i.getPortee());
        return incompatibilites.save(i);
    }

    @DeleteMapping("/incompatibilites/{id}")
    @Transactional
    public void retirerIncompatibilite(@PathVariable UUID id) {
        Incompatibilite i = incompatibilites.findById(id).orElseThrow(() -> ApiException.introuvable("Incompatibilité"));
        incompatibilites.delete(i);
        audit.tracer("INCOMPATIBILITE_RETIREE", "INCOMPATIBILITE", id, i.getRoleA() + "/" + i.getRoleB());
    }
}
