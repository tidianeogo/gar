package sn.seap.acces;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import sn.seap.parametrage.Niveau;
import sn.seap.parametrage.NiveauRepository;
import sn.seap.resultats.Noeud;
import sn.seap.resultats.NoeudRepository;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Module « Administration des accès » (réservé au rôle de realm ADMIN_ACCES). */
@RestController
@RequestMapping("/api/admin/acces")
public class AccesController {
    private final AccesService service;
    private final UtilisateurRepository utilisateurs;
    private final UniteOrgRepository unites;
    private final AffectationRepository affectations;
    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;

    public AccesController(AccesService service, UtilisateurRepository utilisateurs, UniteOrgRepository unites,
                           AffectationRepository affectations, NoeudRepository noeuds, NiveauRepository niveaux) {
        this.service = service; this.utilisateurs = utilisateurs; this.unites = unites;
        this.affectations = affectations; this.noeuds = noeuds; this.niveaux = niveaux;
    }

    // ---- vues
    public record UniteVue(UUID id, UUID parentId, String code, String libelle, int profondeur, long nbUtilisateurs) {}
    public record UtilisateurVue(UUID id, String identifiant, String email, String prenom, String nom, String nomComplet,
                                 String fonction, UUID uniteOrgId, String unite, UUID superieurId, String superieur,
                                 Set<String> modules, String statut, boolean relieKeycloak, String derniereConnexion,
                                 long nbAffectations) {}
    public record AffectationVue(UUID id, UUID utilisateurId, String utilisateur, String role, String roleLibelle,
                                 UUID noeudId, String noeud, String niveau, boolean inclutDescendants,
                                 LocalDate debut, LocalDate fin, boolean active) {}
    public record NoeudRef(UUID id, UUID parentId, String code, String libelle, String niveau, int profondeur, boolean porteSaisie) {}

    // ---- unités
    @GetMapping("/unites")
    @Transactional(readOnly = true)
    public List<UniteVue> unites() {
        Map<UUID, Long> parUnite = utilisateurs.findAll().stream().filter(u -> u.getUniteOrgId() != null)
                .collect(Collectors.groupingBy(Utilisateur::getUniteOrgId, Collectors.counting()));
        return unites.findAllByOrderByCheminAsc().stream().map(u -> new UniteVue(u.getId(), u.getParentId(), u.getCode(),
                u.getLibelle(), (int) u.getChemin().chars().filter(c -> c == '/').count() - 2,
                parUnite.getOrDefault(u.getId(), 0L))).toList();
    }

    public record UniteForm(UUID parentId, @NotBlank String code, @NotBlank String libelle) {}

    @PostMapping("/unites")
    public UniteOrg creerUnite(@Valid @RequestBody UniteForm f) { return service.creerUnite(f.parentId(), f.code(), f.libelle()); }

    @PutMapping("/unites/{id}")
    public UniteOrg modifierUnite(@PathVariable UUID id, @RequestBody UniteForm f) { return service.modifierUnite(id, f.code(), f.libelle()); }

    @DeleteMapping("/unites/{id}")
    public void supprimerUnite(@PathVariable UUID id) { service.supprimerUnite(id); }

    // ---- utilisateurs
    @GetMapping("/utilisateurs")
    @Transactional(readOnly = true)
    public List<UtilisateurVue> utilisateurs() {
        List<Utilisateur> tous = utilisateurs.findAllByOrderByNomAscPrenomAsc();
        Map<UUID, Utilisateur> parId = tous.stream().collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        Map<UUID, String> libUnites = unites.findAll().stream().collect(Collectors.toMap(UniteOrg::getId, UniteOrg::getLibelle));
        Map<UUID, Long> nbAff = affectations.findAll().stream().collect(Collectors.groupingBy(Affectation::getUtilisateurId, Collectors.counting()));
        return tous.stream().map(u -> vue(u, parId, libUnites, nbAff)).toList();
    }

    private static UtilisateurVue vue(Utilisateur u, Map<UUID, Utilisateur> parId, Map<UUID, String> libUnites, Map<UUID, Long> nbAff) {
        Utilisateur sup = u.getSuperieurId() == null ? null : parId.get(u.getSuperieurId());
        return new UtilisateurVue(u.getId(), u.getIdentifiant(), u.getEmail(), u.getPrenom(), u.getNom(), u.nomComplet(),
                u.getFonction(), u.getUniteOrgId(), libUnites.get(u.getUniteOrgId()), u.getSuperieurId(),
                sup == null ? null : sup.nomComplet(), u.modules(), u.getStatut(), u.getKeycloakSub() != null,
                u.getDerniereConnexion() == null ? null : u.getDerniereConnexion().toString(), nbAff.getOrDefault(u.getId(), 0L));
    }

    public record UtilisateurForm(@NotBlank String identifiant, String email, String prenom, String nom, String fonction,
                                  UUID uniteOrgId, UUID superieurId, Set<String> modules, String statut) {
        AccesService.DonneesUtilisateur donnees() {
            return new AccesService.DonneesUtilisateur(identifiant, email, prenom, nom, fonction, uniteOrgId, superieurId, modules, statut);
        }
    }

    public record CompteCreeVue(UUID id, String identifiant, String motDePasseTemporaire) {}

    @PostMapping("/utilisateurs")
    public CompteCreeVue creer(@Valid @RequestBody UtilisateurForm f) {
        AccesService.CompteCree c = service.creerUtilisateur(f.donnees());
        return new CompteCreeVue(c.utilisateur().getId(), c.utilisateur().getIdentifiant(), c.motDePasseTemporaire());
    }

    @PatchMapping("/utilisateurs/{id}")
    public Map<String, Object> modifier(@PathVariable UUID id, @RequestBody UtilisateurForm f) {
        Utilisateur u = service.modifierUtilisateur(id, f.donnees());
        return Map.of("id", u.getId(), "statut", u.getStatut());
    }

    @PostMapping("/utilisateurs/{id}/mot-de-passe")
    public Map<String, String> reinitialiser(@PathVariable UUID id) {
        String mdp = service.reinitialiserMotDePasse(id);
        return mdp == null ? Map.of("message", "Réinitialisation simulée (Keycloak non piloté)") : Map.of("motDePasseTemporaire", mdp);
    }

    // ---- affectations
    @GetMapping("/affectations")
    @Transactional(readOnly = true)
    public List<AffectationVue> affectations(@RequestParam(required = false) UUID utilisateurId,
                                             @RequestParam(required = false) UUID noeudId) {
        List<Affectation> liste = utilisateurId != null ? affectations.findByUtilisateurId(utilisateurId)
                : noeudId != null ? affectations.findByNoeudId(noeudId) : affectations.findAll();
        return vues(liste);
    }

    List<AffectationVue> vues(List<Affectation> liste) {
        Map<UUID, Utilisateur> us = utilisateurs.findAllById(liste.stream().map(Affectation::getUtilisateurId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        Map<UUID, Noeud> ns = noeuds.findAllById(liste.stream().map(Affectation::getNoeudId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Noeud::getId, Function.identity()));
        Map<UUID, String> nivs = niveaux.findAll().stream().collect(Collectors.toMap(Niveau::getId, Niveau::getLibelle));
        LocalDate auj = LocalDate.now();
        return liste.stream().map(a -> {
            Noeud n = a.getNoeudId() == null ? null : ns.get(a.getNoeudId());
            Utilisateur u = us.get(a.getUtilisateurId());
            return new AffectationVue(a.getId(), a.getUtilisateurId(), u == null ? "?" : u.nomComplet(), a.getRole().name(),
                    a.getRole().getLibelle(), a.getNoeudId(), n == null ? "Toute l'organisation" : n.getCode() + " · " + n.getLibelle(),
                    n == null ? null : nivs.get(n.getNiveauId()), a.isInclutDescendants(), a.getDebut(), a.getFin(), a.estActive(auj));
        }).sorted(Comparator.comparing(AffectationVue::utilisateur).thenComparing(AffectationVue::noeud)).toList();
    }

    public record AffectationForm(@NotNull UUID utilisateurId, @NotNull RoleMetier role, UUID noeudId,
                                  Boolean inclutDescendants, LocalDate debut, LocalDate fin) {}

    @PostMapping("/affectations")
    public Map<String, UUID> affecter(@Valid @RequestBody AffectationForm f) {
        Affectation a = service.affecter(new AccesService.DonneesAffectation(f.utilisateurId(), f.role(), f.noeudId(),
                f.inclutDescendants(), f.debut(), f.fin()));
        return Map.of("id", a.getId());
    }

    @DeleteMapping("/affectations/{id}")
    public void retirer(@PathVariable UUID id) { service.retirerAffectation(id); }

    // ---- référentiels utiles à l'écran
    @GetMapping("/roles")
    public List<Map<String, Object>> roles() {
        return Arrays.stream(RoleMetier.values()).map(r -> Map.<String, Object>of("code", r.name(), "libelle", r.getLibelle(),
                "permissions", r.getPermissions())).toList();
    }

    @GetMapping("/noeuds")
    @Transactional(readOnly = true)
    public List<NoeudRef> noeuds() {
        Map<UUID, Niveau> nivs = niveaux.findAll().stream().collect(Collectors.toMap(Niveau::getId, Function.identity()));
        return noeuds.findByCheminStartingWithOrderByCheminAsc("/").stream().map(n -> {
            Niveau nv = nivs.get(n.getNiveauId());
            return new NoeudRef(n.getId(), n.getParentId(), n.getCode(), n.getLibelle(), nv == null ? "" : nv.getLibelle(),
                    n.getProfondeur(), nv != null && nv.isPorteSaisie());
        }).toList();
    }

    @GetMapping("/synthese")
    @Transactional(readOnly = true)
    public Map<String, Object> synthese() {
        Map<UUID, Niveau> nivs = niveaux.findAll().stream().collect(Collectors.toMap(Niveau::getId, Function.identity()));
        List<Noeud> feuilles = noeuds.findAll().stream().filter(n -> {
            Niveau nv = nivs.get(n.getNiveauId());
            return nv != null && nv.isPorteSaisie();
        }).toList();
        Map<String, List<Noeud>> sans = service.noeudsSansAgent(feuilles);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("comptesActifs", utilisateurs.countByStatut("ACTIF"));
        res.put("comptesEnAttente", utilisateurs.countByStatut("EN_ATTENTE"));
        res.put("comptesDesactives", utilisateurs.countByStatut("DESACTIVE"));
        res.put("affectations", affectations.count());
        res.put("noeudsSaisie", feuilles.size());
        res.put("sansAgentPhysique", sans.get("sansAgentPhysique").stream().map(n -> n.getCode() + " · " + n.getLibelle()).toList());
        res.put("sansAgentFinancier", sans.get("sansAgentFinancier").stream().map(n -> n.getCode() + " · " + n.getLibelle()).toList());
        return res;
    }
}
