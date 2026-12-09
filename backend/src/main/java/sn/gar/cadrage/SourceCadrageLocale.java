package sn.gar.cadrage;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Remplaçant local du MS Cadrage : PND et axes de démonstration, aucune enveloppe notifiée (le tableau CAD-ENV
 * l'indique). Sera remplacé par un client de l'API {@code GET /api/v1/cadrage/pnd} et {@code /cadrage/enveloppes}.
 */
@Component
public class SourceCadrageLocale implements SourceCadrage {
    private static final Plan PLAN = new Plan("PND-2025", "Plan national de développement 2025-2029", 2025, 2029);
    private static final List<AxePnd> AXES = List.of(
            new AxePnd("PND-2025-AX1", "Axe 1 — Économie compétitive et souveraineté"),
            new AxePnd("PND-2025-AX2", "Axe 2 — Capital humain de qualité et équité sociale"),
            new AxePnd("PND-2025-AX3", "Axe 3 — Gouvernance, institutions, paix et sécurité"),
            new AxePnd("PND-2025-AX4", "Axe 4 — Aménagement et développement durables"));

    @Override public Plan plan() { return PLAN; }
    @Override public List<AxePnd> axes() { return AXES; }
    @Override public List<Enveloppe> enveloppes(String codeMinistere, int campagne) { return List.of(); }
    @Override public String libelle() { return "MS Cadrage (données de démonstration)"; }
}
