package sn.gar.commun;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import sn.gar.acces.Utilisateur;
import sn.gar.acces.UtilisateurRepository;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Utilisateur connecté. À la première connexion, le compte Keycloak est relié à la fiche
 * GAR de même identifiant (créée par l'administrateur des accès) ou, à défaut, une fiche
 * est créée automatiquement (cas d'un annuaire fédéré).
 */
@Component
public class UtilisateurCourant {
    private static final String ATTR = "gar.utilisateur";
    private final UtilisateurRepository repo;

    public UtilisateurCourant(UtilisateurRepository repo) { this.repo = repo; }

    public Jwt jwt() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a instanceof JwtAuthenticationToken t ? t.getToken() : null;
    }

    public String identifiant() {
        Jwt j = jwt();
        if (j == null) return null;
        String u = j.getClaimAsString("preferred_username");
        return u != null ? u : j.getSubject();
    }

    public String libelle() {
        Jwt j = jwt();
        if (j == null) return "système";
        String nom = j.getClaimAsString("name");
        return identifiant() + (nom != null ? " (" + nom + ")" : "");
    }

    public Set<String> rolesRealm() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null) return Set.of();
        return a.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(s -> s.startsWith("ROLE_")).map(s -> s.substring(5)).collect(Collectors.toSet());
    }

    /** Fiche GAR de l'utilisateur connecté (créée ou reliée au besoin). */
    @Transactional
    public Utilisateur utilisateur() {
        RequestAttributes ra = RequestContextHolder.getRequestAttributes();
        if (ra != null && ra.getAttribute(ATTR, RequestAttributes.SCOPE_REQUEST) instanceof Utilisateur u) return u;
        Jwt j = jwt();
        if (j == null || TenantContext.get() == null || TenantContext.AUCUN.equals(TenantContext.get()))
            throw ApiException.interdit("Aucun compte d'organisation pour cette session");
        String sub = j.getSubject();
        Utilisateur u = repo.findByKeycloakSub(sub).orElseGet(() -> {
            Utilisateur x = repo.findByIdentifiantIgnoreCase(identifiant()).orElseGet(() -> {
                Utilisateur n = new Utilisateur();
                n.setIdentifiant(identifiant());
                return n;
            });
            x.setKeycloakSub(sub);
            if (x.getEmail() == null) x.setEmail(j.getClaimAsString("email"));
            if (x.getPrenom() == null) x.setPrenom(j.getClaimAsString("given_name"));
            if (x.getNom() == null) x.setNom(j.getClaimAsString("family_name"));
            return repo.save(x);
        });
        if (!"ACTIF".equals(u.getStatut())) throw ApiException.interdit("Compte désactivé ou en attente d'activation");
        if (u.getDerniereConnexion() == null || u.getDerniereConnexion().isBefore(OffsetDateTime.now().minusMinutes(15))) {
            u.setDerniereConnexion(OffsetDateTime.now());
            u = repo.save(u);
        }
        if (ra != null) ra.setAttribute(ATTR, u, RequestAttributes.SCOPE_REQUEST);
        return u;
    }

    public UUID id() { return utilisateur().getId(); }

    /** Identifiant de l'utilisateur connecté, ou null pour un traitement système (changement de phase, démonstration). */
    public UUID utilisateurOuNull() {
        if (jwt() == null) return null;
        try { return id(); } catch (ApiException e) { return null; }
    }
}
