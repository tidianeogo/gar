package sn.seap.plateforme;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import sn.seap.commun.TenantContext;
import sn.seap.config.SeapProperties;

import java.io.IOException;

/**
 * Positionne l'organisation courante à partir du realm émetteur du jeton.
 * Le realm plateforme n'ouvre aucune organisation : la console plateforme ne voit pas les données métier.
 */
@Component
public class TenantRealmFilter extends OncePerRequestFilter {
    private final TenantRegistry registry;
    private final SeapProperties props;

    public TenantRealmFilter(TenantRegistry registry, SeapProperties props) {
        this.registry = registry;
        this.props = props;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        try {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
                String iss = jwt.getToken().getClaimAsString("iss");
                String realm = iss.substring(iss.lastIndexOf('/') + 1);
                if (realm.equals(props.keycloak().platformRealm())) {
                    // La console plateforme ne lit aucune donnée métier.
                    String uri = req.getRequestURI();
                    if (!uri.startsWith("/api/plateforme/") && !uri.equals("/api/moi")) {
                        res.sendError(403, "Compte plateforme : accès aux données des organisations refusé");
                        return;
                    }
                    TenantContext.set(TenantContext.AUCUN);
                } else {
                    Tenant t = registry.parRealm(realm).orElse(null);
                    if (t == null || !"ACTIF".equals(t.getStatut())) {
                        res.sendError(403, "Organisation inconnue ou suspendue");
                        return;
                    }
                    TenantContext.set(t.getId());
                }
            }
            chain.doFilter(req, res);
        } finally {
            TenantContext.clear();
        }
    }
}
