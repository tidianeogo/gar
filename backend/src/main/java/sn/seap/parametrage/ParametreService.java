package sn.seap.parametrage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;

/** Lecture typée et mise en cache des paramètres fonctionnels d'une organisation. */
@Service
public class ParametreService {
    private final ParametreRepository repo;
    private final ObjectMapper json;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final Cache<UUID, Map<String, String>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(10)).maximumSize(5_000).build();

    public ParametreService(ParametreRepository repo, ObjectMapper json, AuditService audit, UtilisateurCourant courant) {
        this.repo = repo;
        this.json = json;
        this.audit = audit;
        this.courant = courant;
    }

    public record SeuilsIeb(BigDecimal haut, BigDecimal aligne, BigDecimal vigilance) {}

    public record ParametreVue(String cle, String libelle, String description, String type, String options,
                               String valeur, String valeurDefaut, boolean aValider, boolean modifie,
                               int version, String modifiePar, OffsetDateTime modifieLe) {}

    private Map<String, String> valeurs() {
        UUID t = TenantContext.require();
        return cache.get(t, k -> {
            Map<String, String> m = new HashMap<>();
            repo.findAll().forEach(p -> m.put(p.getCle(), p.getValeur()));
            return m;
        });
    }

    public String brut(String cle) {
        String v = valeurs().get(cle);
        if (v != null) return v;
        ParametresParDefaut.Definition d = ParametresParDefaut.CATALOGUE.get(cle);
        return d == null ? null : d.valeurDefaut();
    }

    private JsonNode noeud(String cle) {
        try { return json.readTree(brut(cle)); }
        catch (Exception e) { throw new IllegalStateException("Paramètre illisible : " + cle, e); }
    }

    public String texte(String cle) { return noeud(cle).asText(); }
    public int entier(String cle) { return noeud(cle).asInt(); }
    public BigDecimal nombre(String cle) { return noeud(cle).decimalValue(); }

    public SeuilsIeb seuilsIeb() {
        JsonNode n = noeud(ParametresParDefaut.SEUILS_IEB);
        return new SeuilsIeb(n.get("haut").decimalValue(), n.get("aligne").decimalValue(), n.get("vigilance").decimalValue());
    }

    @Transactional(readOnly = true)
    public List<ParametreVue> lister() {
        Map<String, Parametre> existants = new HashMap<>();
        repo.findAll().forEach(p -> existants.put(p.getCle(), p));
        List<ParametreVue> res = new ArrayList<>();
        for (ParametresParDefaut.Definition d : ParametresParDefaut.CATALOGUE.values()) {
            Parametre p = existants.get(d.cle());
            res.add(new ParametreVue(d.cle(), d.libelle(), d.description(), d.type(), d.options(),
                    p != null ? p.getValeur() : d.valeurDefaut(), d.valeurDefaut(), d.aValider(),
                    p != null && !p.getValeur().equals(d.valeurDefaut()),
                    p != null ? p.getVersion() : 0, p != null ? p.getModifiePar() : null,
                    p != null ? p.getModifieLe() : null));
        }
        return res;
    }

    @Transactional
    public void modifier(String cle, String valeur) {
        ParametresParDefaut.Definition d = ParametresParDefaut.CATALOGUE.get(cle);
        if (d == null) throw ApiException.introuvable("Paramètre " + cle);
        JsonNode n;
        try { n = json.readTree(valeur); }
        catch (Exception e) { throw ApiException.invalide("Valeur JSON invalide"); }
        controler(d, n);
        Parametre p = repo.findByCle(cle).orElseGet(() -> { Parametre x = new Parametre(); x.setCle(cle); x.setVersion(0); return x; });
        String avant = p.getValeur();
        p.setValeur(n.toString());
        p.setVersion(p.getVersion() + 1);
        p.setModifiePar(courant.identifiant());
        p.setModifieLe(OffsetDateTime.now());
        repo.save(p);
        audit.tracer("PARAMETRE_MODIFIE", "PARAMETRE", cle, "avant=" + avant + " ; après=" + p.getValeur());
        cache.invalidate(TenantContext.require());
    }

    private void controler(ParametresParDefaut.Definition d, JsonNode n) {
        switch (d.type()) {
            case "SEUILS" -> {
                if (!n.has("haut") || !n.has("aligne") || !n.has("vigilance"))
                    throw ApiException.invalide("Les trois bornes haut, aligne et vigilance sont requises");
                double h = n.get("haut").asDouble(), a = n.get("aligne").asDouble(), v = n.get("vigilance").asDouble();
                if (!(v > 0 && v < a && a <= 1.0 && h >= 1.0))
                    throw ApiException.invalide("Bornes incohérentes : il faut 0 < vigilance < aligné ≤ 1 ≤ haut");
            }
            case "CHOIX" -> {
                if (!Arrays.asList(d.options().split(",")).contains(n.asText()))
                    throw ApiException.invalide("Valeur non autorisée ; choix possibles : " + d.options());
            }
            case "ENTIER" -> {
                if (!n.canConvertToInt()) throw ApiException.invalide("Un entier est attendu");
                if (d.options() != null && !Arrays.asList(d.options().split(",")).contains(n.asText()))
                    throw ApiException.invalide("Valeurs possibles : " + d.options());
            }
            case "NOMBRE" -> { if (!n.isNumber() || n.asDouble() < 0) throw ApiException.invalide("Un nombre positif est attendu"); }
            case "BOOLEEN" -> { if (!n.isBoolean()) throw ApiException.invalide("true ou false attendu"); }
            default -> {}
        }
    }

    public void invaliderCache() { cache.invalidateAll(); }
}
