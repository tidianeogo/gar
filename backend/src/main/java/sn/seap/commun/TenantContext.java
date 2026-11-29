package sn.seap.commun;

import java.util.UUID;

/**
 * Organisation (locataire) courante, portée par le fil d'exécution de la requête.
 */
public final class TenantContext {
    /** Valeur sentinelle quand aucune organisation n'est positionnée (console plateforme). */
    public static final UUID AUCUN = new UUID(0L, 0L);
    private static final ThreadLocal<UUID> COURANT = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(UUID tenantId) { COURANT.set(tenantId); }
    public static UUID get() { return COURANT.get(); }
    public static UUID require() {
        UUID id = COURANT.get();
        if (id == null) throw new ApiException(403, "Aucune organisation associée à la session");
        return id;
    }
    public static void clear() { COURANT.remove(); }

    /** Exécute un traitement dans le contexte d'une organisation donnée. */
    public static <T> T executer(UUID tenantId, java.util.function.Supplier<T> action) {
        UUID avant = COURANT.get();
        COURANT.set(tenantId);
        try { return action.get(); }
        finally { if (avant == null) COURANT.remove(); else COURANT.set(avant); }
    }
}
