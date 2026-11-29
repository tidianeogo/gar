package sn.seap.acces;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;
import sn.seap.acces.RoleMetier.Permission;
import sn.seap.commun.ApiException;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;
import sn.seap.resultats.Noeud;
import sn.seap.resultats.NoeudRepository;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

/**
 * Périmètre de l'utilisateur connecté, déduit de ses affectations :
 * <ul>
 *   <li>vers le bas (top-down) : un rôle sur un nœud vaut pour tous ses descendants
 *       si l'affectation inclut les descendants ;</li>
 *   <li>vers le haut (bottom-up) : les ancêtres d'un nœud affecté sont lisibles en
 *       consolidation seulement, pour voir à quoi l'on contribue.</li>
 * </ul>
 * Les affectations sont mises en cache par utilisateur et invalidées à chaque modification.
 */
@Service
public class PerimetreService {
    private final AffectationRepository affectations;
    private final UtilisateurCourant courant;
    private final NoeudRepository noeuds;
    private final Cache<UUID, List<Affectation>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5)).maximumSize(20_000).build();

    public PerimetreService(AffectationRepository affectations, UtilisateurCourant courant, NoeudRepository noeuds) {
        this.affectations = affectations;
        this.courant = courant;
        this.noeuds = noeuds;
    }

    public List<Affectation> affectationsActives(UUID utilisateurId) {
        LocalDate j = LocalDate.now();
        return cache.get(utilisateurId, affectations::findByUtilisateurId).stream()
                .filter(a -> a.estActive(j)).toList();
    }

    public void invalider(UUID utilisateurId) { cache.invalidate(utilisateurId); }
    public void invaliderTout() { cache.invalidateAll(); }

    /** Rôles de l'utilisateur courant applicables à un nœud (affectation sur le nœud, un ancêtre ou toute l'organisation). */
    public Set<RoleMetier> roles(Noeud n) {
        return roles(courant.id(), n);
    }

    public Set<RoleMetier> roles(UUID utilisateurId, Noeud n) {
        Set<UUID> ancetres = new HashSet<>(n.ancetres());
        Set<RoleMetier> res = EnumSet.noneOf(RoleMetier.class);
        for (Affectation a : affectationsActives(utilisateurId)) {
            if (a.getNoeudId() == null
                    || a.getNoeudId().equals(n.getId())
                    || (a.isInclutDescendants() && ancetres.contains(a.getNoeudId()))) {
                res.add(a.getRole());
            }
        }
        return res;
    }

    public Set<Permission> permissions(Noeud n) {
        Set<Permission> p = EnumSet.noneOf(Permission.class);
        roles(n).forEach(r -> p.addAll(r.getPermissions()));
        return p;
    }

    public boolean peut(Noeud n, Permission p) { return permissions(n).contains(p); }

    public void exiger(Noeud n, Permission p) {
        if (!peut(n, p)) throw ApiException.interdit("Action non autorisée sur « " + n.getLibelle() + " » pour votre profil");
    }

    /** Vrai si le nœud est un ancêtre d'un nœud affecté (lecture ascendante des consolidations). */
    public boolean estAscendantVisible(Noeud n) {
        String marque = "/" + n.getId() + "/";
        for (Affectation a : affectationsActives(courant.id())) {
            if (a.getNoeudId() == null) return true;
        }
        return cheminsAffectes().stream().anyMatch(c -> c.contains(marque));
    }

    /** Lecture autorisée (détail ou consolidation ascendante). */
    public boolean peutVoir(Noeud n) {
        return peut(n, Permission.LIRE) || estAscendantVisible(n);
    }

    public void exigerVue(Noeud n) {
        if (!peutVoir(n)) throw ApiException.interdit("Ce nœud est hors de votre périmètre");
    }

    /** Identifiants des nœuds directement affectés à l'utilisateur courant ; vide + toutOrganisation si affectation globale. */
    public Set<UUID> noeudsAffectes() {
        Set<UUID> s = new LinkedHashSet<>();
        for (Affectation a : affectationsActives(courant.id())) if (a.getNoeudId() != null) s.add(a.getNoeudId());
        return s;
    }

    public boolean toutOrganisation() {
        return affectationsActives(courant.id()).stream().anyMatch(a -> a.getNoeudId() == null);
    }

    private List<String> cheminsAffectes() {
        return noeuds.findAllById(noeudsAffectes()).stream().map(Noeud::getChemin).toList();
    }

    public UUID tenant() { return TenantContext.require(); }
}
