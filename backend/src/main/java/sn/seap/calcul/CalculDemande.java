package sn.seap.calcul;

import java.util.UUID;

/** Événement publié après une validation ou une modification de planification : recalcul à faire. */
public record CalculDemande(UUID tenantId, UUID noeudId, UUID periodeId) {}
