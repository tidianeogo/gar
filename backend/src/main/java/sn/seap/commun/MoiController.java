package sn.seap.commun;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import sn.seap.acces.Affectation;
import sn.seap.acces.PerimetreService;
import sn.seap.acces.Utilisateur;
import sn.seap.acces.UtilisateurRepository;
import sn.seap.parametrage.*;
import sn.seap.plateforme.Tenant;
import sn.seap.plateforme.TenantRepository;
import sn.seap.resultats.Noeud;
import sn.seap.resultats.NoeudRepository;

import java.util.*;

/** Profil de l'utilisateur connecté et informations publiques d'aiguillage vers le bon realm. */
@RestController
public class MoiController {
    private final UtilisateurCourant courant;
    private final PerimetreService perimetre;
    private final TenantRepository tenants;
    private final NiveauRepository niveaux;
    private final PeriodeRepository periodes;
    private final PeriodeService periodeService;
    private final NoeudRepository noeuds;
    private final UtilisateurRepository utilisateurs;
    private final ParametreService parametres;

    public MoiController(UtilisateurCourant courant, PerimetreService perimetre, TenantRepository tenants, NiveauRepository niveaux,
                         PeriodeRepository periodes, PeriodeService periodeService, NoeudRepository noeuds,
                         UtilisateurRepository utilisateurs, ParametreService parametres) {
        this.courant = courant; this.perimetre = perimetre; this.tenants = tenants; this.niveaux = niveaux;
        this.periodes = periodes; this.periodeService = periodeService; this.noeuds = noeuds;
        this.utilisateurs = utilisateurs; this.parametres = parametres;
    }

    @GetMapping("/api/moi")
    @Transactional
    public Map<String, Object> moi() {
        Map<String, Object> r = new LinkedHashMap<>();
        Set<String> modules = courant.rolesRealm();
        r.put("identifiant", courant.identifiant());
        r.put("modules", new TreeSet<>(modules));
        UUID t = TenantContext.get();
        if (t == null || TenantContext.AUCUN.equals(t)) {
            r.put("plateforme", true);
            r.put("nomComplet", Optional.ofNullable(courant.jwt().getClaimAsString("name")).orElse(courant.identifiant()));
            return r;
        }
        Utilisateur u = courant.utilisateur();
        // copie des rôles de modules pour le contrôle des incompatibilités globales
        Set<String> admin = new TreeSet<>(modules);
        admin.retainAll(Set.of("ADMIN_ACCES", "ADMIN_FONCTIONNEL", "AUDITEUR"));
        String joint = String.join(",", admin);
        if (!joint.equals(Objects.toString(u.getRolesModules(), ""))) { u.setRolesModules(joint); utilisateurs.save(u); }

        Tenant tn = tenants.findById(t).orElseThrow();
        r.put("plateforme", false);
        r.put("id", u.getId());
        r.put("nomComplet", u.nomComplet());
        r.put("fonction", u.getFonction());
        r.put("organisation", Map.of("code", tn.getCode(), "nom", tn.getNom(), "type", tn.getType(), "devise", tn.getDevise()));
        List<Map<String, Object>> affs = new ArrayList<>();
        for (Affectation a : perimetre.affectationsActives(u.getId())) {
            Noeud n = a.getNoeudId() == null ? null : noeuds.findById(a.getNoeudId()).orElse(null);
            affs.add(Map.of("role", a.getRole().name(), "roleLibelle", a.getRole().getLibelle(),
                    "noeudId", a.getNoeudId() == null ? "" : a.getNoeudId().toString(),
                    "noeud", n == null ? "Toute l'organisation" : n.getCode() + " · " + n.getLibelle()));
        }
        r.put("affectations", affs);
        r.put("niveaux", niveaux.findAllByOrderByRangAsc().stream().map(n -> Map.of("rang", n.getRang(), "libelle", n.getLibelle(),
                "libellePluriel", n.getLibellePluriel(), "porteSaisie", n.isPorteSaisie())).toList());
        r.put("periodes", periodes.findAllByOrderByDebutAsc());
        Periode c = periodeService.courante();
        r.put("periodeCourante", c == null ? null : c.getId());
        r.put("seuilsIeb", parametres.seuilsIeb());
        r.put("circuitValidation", parametres.entier(ParametresParDefaut.CIRCUIT_VALIDATION));
        r.put("seuilRegularite", parametres.nombre(ParametresParDefaut.SEUIL_REGULARITE));
        r.put("deblocagePaiements", parametres.texte(ParametresParDefaut.DEBLOCAGE_PAIEMENTS));
        return r;
    }

    /** Aiguillage de la page de connexion : code d'organisation → realm Keycloak. */
    @GetMapping("/api/public/organisations/{code}")
    @Transactional(readOnly = true)
    public Map<String, String> organisation(@PathVariable String code) {
        Tenant t = tenants.findByCodeIgnoreCase(code.trim()).filter(x -> "ACTIF".equals(x.getStatut()))
                .orElseThrow(() -> ApiException.introuvable("Organisation"));
        return Map.of("code", t.getCode(), "nom", t.getNom(), "realm", t.getRealmKeycloak());
    }
}
