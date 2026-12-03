package sn.gar.credits;

import java.math.BigDecimal;

/**
 * Crédits planifiés d'un nœud budgétaire (action ou programme) pour un exercice, en double comptabilité UEMOA :
 * autorisations d'engagement (AE) et crédits de paiement (CP), votés en LFI et ouverts (après révisions,
 * virements, LFR).
 */
public record Credits(int exercice, BigDecimal aeLfi, BigDecimal cpLfi, BigDecimal aeOuverts, BigDecimal cpOuverts) {
    public static Credits zero(int exercice) {
        return new Credits(exercice, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public BigDecimal lfi(String categorie) { return "AE".equals(categorie) ? aeLfi : cpLfi; }

    public BigDecimal ouverts(String categorie) { return "AE".equals(categorie) ? aeOuverts : cpOuverts; }
}
