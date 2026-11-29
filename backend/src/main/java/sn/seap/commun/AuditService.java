package sn.seap.commun;

import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Journal d'audit inaltérable : chaque entrée est chaînée à la précédente par
 * une empreinte SHA-256, ce qui rend toute modification a posteriori détectable.
 */
@Service
public class AuditService {
    private final JournalAuditRepository repo;
    private final EntityManager em;
    private final UtilisateurCourant courant;

    public AuditService(JournalAuditRepository repo, EntityManager em, UtilisateurCourant courant) {
        this.repo = repo;
        this.em = em;
        this.courant = courant;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void tracer(String action, String objetType, Object objetId, String details) {
        UUID tenant = TenantContext.get();
        if (TenantContext.AUCUN.equals(tenant)) tenant = null;
        // Sérialise les écritures du journal d'une même organisation (chaînage strict).
        long cle = tenant == null ? 0L : tenant.getMostSignificantBits() ^ tenant.getLeastSignificantBits();
        em.createNativeQuery("select pg_advisory_xact_lock(:k)").setParameter("k", cle).getSingleResult();

        String precedent = (tenant == null ? repo.findFirstByTenantIdIsNullOrderByIdDesc()
                : repo.findFirstByTenantIdOrderByIdDesc(tenant))
                .map(JournalAudit::getHashChaine).orElse("0".repeat(64));
        OffsetDateTime maintenant = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
        String acteur = courant.libelle();
        String id = objetId == null ? null : objetId.toString();
        String hash = empreinte(precedent, tenant, acteur, action, objetType, id, details, maintenant);
        repo.save(new JournalAudit(tenant, acteur, action, objetType, id, details, maintenant, precedent, hash));
    }

    /** Vérifie l'intégrité de la chaîne d'une organisation ; renvoie l'id de la première entrée altérée, ou null. */
    @Transactional(readOnly = true)
    public Long verifierChaine(UUID tenant) {
        String precedent = "0".repeat(64);
        for (JournalAudit j : repo.tousDansOrdre(tenant)) {
            String attendu = empreinte(precedent, j.getTenantId(), j.getActeur(), j.getAction(), j.getObjetType(),
                    j.getObjetId(), j.getDetails(), j.getHorodatage());
            if (!attendu.equals(j.getHashChaine()) || !precedent.equals(j.getHashPrecedent())) return j.getId();
            precedent = j.getHashChaine();
        }
        return null;
    }

    @Transactional(readOnly = true)
    public List<JournalAudit> derniers(int n) {
        UUID tenant = TenantContext.get();
        return (tenant == null || TenantContext.AUCUN.equals(tenant))
                ? repo.derniersPlateforme(PageRequest.of(0, n))
                : repo.derniers(tenant, PageRequest.of(0, n));
    }

    private static String empreinte(String precedent, UUID tenant, String acteur, String action, String type,
                                    String id, String details, OffsetDateTime h) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String s = String.join("|", precedent, String.valueOf(tenant), String.valueOf(acteur), action,
                    String.valueOf(type), String.valueOf(id), String.valueOf(details),
                    String.valueOf(h.toInstant().toEpochMilli() * 1000 + h.getNano() / 1000 % 1000));
            return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
