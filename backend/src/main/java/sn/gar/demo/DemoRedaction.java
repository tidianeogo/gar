package sn.gar.demo;

import org.springframework.stereotype.Component;
import sn.gar.acces.Utilisateur;
import sn.gar.acces.UtilisateurRepository;
import sn.gar.credits.ProgrammationCredits;
import sn.gar.credits.ProgrammationCreditsRepository;
import sn.gar.performance.ExecutionBudgetaire;
import sn.gar.redaction.*;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Jeu de démonstration du module Rédaction : programmation N+1 à N+3 du remplaçant local du MS Crédits (TBD soumis
 * pour le programme 1, en brouillon pour le programme 2), documents de la campagne en cours ouverts depuis les
 * gabarits proposés, quelques sections rédigées. Toutes les données sont fictives.
 */
@Component
public class DemoRedaction {
    private final RedactionService redaction;
    private final DocumentGarRepository documents;
    private final SectionDocumentRepository sections;
    private final ProgrammationCreditsRepository programmation;
    private final ExecutionBudgetaire execution;
    private final NoeudRepository noeuds;
    private final UtilisateurRepository utilisateurs;

    public DemoRedaction(RedactionService redaction, DocumentGarRepository documents, SectionDocumentRepository sections,
                         ProgrammationCreditsRepository programmation, ExecutionBudgetaire execution, NoeudRepository noeuds,
                         UtilisateurRepository utilisateurs) {
        this.redaction = redaction; this.documents = documents; this.sections = sections; this.programmation = programmation;
        this.execution = execution; this.noeuds = noeuds; this.utilisateurs = utilisateurs;
    }

    public boolean present() { return documents.count() > 0; }

    /** À appeler dans une transaction, dans le contexte de l'organisation de démonstration, après le cadre de performance. */
    public void peupler() {
        int an = LocalDate.now().getYear();
        String[] justifs = {"Extension du réseau de fibre aux régions de l'Est", "Raccordement de 12 sites supplémentaires",
                "Montée en charge du portail des démarches", "Plan de formation pluriannuel des agents", "Réforme du cadre juridique",
                "Outils de pilotage de la performance"};
        int k = 0;
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) {
            for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
                BigDecimal cp = execution.credits(a, an).cpLfi(), ae = execution.credits(a, an).aeLfi();
                for (int d = 1; d <= 3; d++) {
                    ProgrammationCredits x = new ProgrammationCredits();
                    x.setActionId(a.getId());
                    x.setExercice(an + d);
                    x.setAeBase(ae.setScale(0, RoundingMode.HALF_UP));
                    x.setCpBase(cp.setScale(0, RoundingMode.HALF_UP));
                    BigDecimal taux = BigDecimal.valueOf(0.04 + 0.02 * ((k + d) % 3));
                    x.setAeMesures(ae.multiply(taux).setScale(0, RoundingMode.HALF_UP));
                    x.setCpMesures(cp.multiply(taux).setScale(0, RoundingMode.HALF_UP));
                    if (d == 1) x.setJustification(justifs[k % justifs.length]);
                    x.setStatutTbd("1".equals(p.getCode()) ? "SOUMIS" : "BROUILLON");
                    programmation.save(x);
                }
                k++;
            }
        }
        redaction.ouvrirDocuments(an);

        UUID rprog = u("rprog"), raction = u("raction"), cep = u("cep");
        for (DocumentGar d : documents.findByCampagneOrderByTypeDocumentAscCodeAsc(an)) {
            for (SectionDocument s : sections.findByDocumentIdOrderByOrdreAsc(d.getId())) {
                String texte = null;
                String statut = "BROUILLON";
                if (RedactionService.PAP.equals(d.getTypeDocument()) && d.getCode().endsWith("-P1")) {
                    if ("1".equals(s.getNumero())) texte = "<p>Le programme 1 « Infrastructures et services numériques » porte l'extension "
                            + "de la couverture haut débit, la modernisation des infrastructures de l'administration et le développement des "
                            + "services publics en ligne. Il est placé sous la responsabilité du directeur des systèmes d'information.</p>";
                    if ("2".equals(s.getNumero())) texte = "<p>La stratégie du programme s'articule autour de deux objectifs spécifiques :</p>"
                            + "<ul><li>étendre la couverture et la qualité des infrastructures numériques ;</li>"
                            + "<li>développer les services publics en ligne et les compétences numériques.</li></ul>";
                    if ("4.1".equals(s.getNumero())) { texte = "<p>L'action 1.1 poursuit le déploiement de la fibre optique régionale "
                            + "et l'extension de la couverture mobile haut débit dans les zones blanches.</p>"; statut = "INTEGREE"; }
                    if ("4.2".equals(s.getNumero())) { texte = "<p>L'action 1.2 raccorde les sites administratifs à l'intranet "
                            + "gouvernemental et fiabilise le centre de données.</p>"; statut = "SOUMISE"; }
                }
                if (RedactionService.DPPD.equals(d.getTypeDocument()) && "1".equals(s.getNumero()))
                    texte = "<p>Le ministère conçoit et met en œuvre la politique de l'État en matière d'économie numérique, "
                            + "de télécommunications et de modernisation numérique de l'administration.</p>";
                if (texte == null) continue;
                s.setContenu(texte);
                s.setStatut(statut);
                s.setModifiePar(s.getRedacteurId() != null ? s.getRedacteurId() : cep);
                s.setModifieLe(OffsetDateTime.now().minusDays(3));
                sections.save(s);
            }
        }
    }

    private UUID u(String identifiant) {
        return utilisateurs.findByIdentifiantIgnoreCase(identifiant).map(Utilisateur::getId).orElseThrow();
    }
}
