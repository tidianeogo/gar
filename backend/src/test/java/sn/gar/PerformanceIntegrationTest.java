package sn.gar;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scénarios d'acceptation du module Cadre de performance (spécification v0.2, circuits CIR-01 à CIR-05) sur le jeu de démonstration.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Order(1)
class PerformanceIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    static final int AN = LocalDate.now().getYear();
    static RequestPostProcessor qui(String id, String... roles) {
        String[] r = roles.length == 0 ? new String[]{"UTILISATEUR"} : roles;
        return SocleIntegrationTest.qui(id, r);
    }

    JsonNode get(String url, RequestPostProcessor u) throws Exception {
        String s = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url).with(u))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(s);
    }

    JsonNode send(MockHttpServletRequestBuilder b, RequestPostProcessor u, Object body, int attendu) throws Exception {
        String s = mvc.perform(b.with(u).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is(attendu)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return s.isBlank() ? null : json.readTree(s);
    }

    JsonNode referentiel() throws Exception { return get("/api/performance/referentiel", qui("cprog")); }

    static JsonNode parCode(JsonNode l, String code) {
        for (JsonNode n : l) if (code.equals(n.get("code").asText())) return n;
        throw new AssertionError(code + " absent");
    }

    String idProgramme(String code) throws Exception { return parCode(referentiel().get("programmes"), code).get("id").asText(); }

    String idAction(String code) throws Exception {
        for (JsonNode p : referentiel().get("programmes")) for (JsonNode a : p.get("actions"))
            if (code.equals(a.get("code").asText())) return a.get("id").asText();
        throw new AssertionError(code);
    }

    @Test @Order(1)
    void referentielDeDemonstration() throws Exception {
        JsonNode r = referentiel();
        assertThat(r.get("objectifs")).hasSizeGreaterThanOrEqualTo(5);
        assertThat(r.get("indicateurs")).hasSizeGreaterThanOrEqualTo(8);
        assertThat(parCode(r.get("indicateurs"), "IND-1.2-1-02").get("details").get("periodiciteMesure").asText()).isEqualTo("SEMESTRIELLE");
        // Un RPROG ne voit que son programme
        JsonNode rp = get("/api/performance/referentiel", qui("rprog"));
        assertThat(rp.get("programmes")).hasSize(1);
        // Objectifs généraux codifiés OG-<ministère>-nn et rattachés à un axe du PND lu du MS Cadrage
        JsonNode og = parCode(r.get("objectifs"), "OG-27-01");
        assertThat(og.get("details").get("axePnd").asText()).isEqualTo("PND-2025-AX1");
        assertThat(r.get("axesPnd")).hasSizeGreaterThanOrEqualTo(4);
        assertThat(r.get("gel").get("gel").asText()).isEqualTo("CORRECTION");   // campagne en version initiale
    }

    @Test @Order(2)
    void referentielCircuitsCprogEtGelParPhase() throws Exception {
        String p1 = idProgramme("1");
        // Campagne en version initiale : correction possible avec motif seulement
        send(post("/api/performance/objectifs"), qui("rprog"), Map.of("type", "SPECIFIQUE", "libelle", "Objectif de test", "programmeId", p1), 400);
        JsonNode os = send(post("/api/performance/objectifs"), qui("rprog"),
                Map.of("type", "SPECIFIQUE", "libelle", "Objectif de test", "programmeId", p1, "motifCorrection", "Arbitrage de la conférence"), 200);
        assertThat(os.get("code").asText()).startsWith("OS-1-");
        // Objectif spécifique sans action rattachée : soumission refusée
        send(post("/api/performance/objectifs/" + os.get("id").asText() + "/soumettre"), qui("rprog"), Map.of(), 400);
        // Objectifs généraux : CEP / CGestion seulement (R-PERF-015), axe du PND obligatoire à la soumission
        send(post("/api/performance/objectifs"), qui("rprog"), Map.of("type", "GENERAL", "libelle", "x", "motifCorrection", "m"), 403);
        JsonNode sansAxe = send(post("/api/performance/objectifs"), qui("cep"),
                Map.of("type", "GENERAL", "libelle", "Objectif général sans axe", "motifCorrection", "m"), 200);
        assertThat(sansAxe.get("code").asText()).startsWith("OG-27-");
        assertThat(send(post("/api/performance/objectifs/" + sansAxe.get("id").asText() + "/soumettre"), qui("cep"), Map.of(), 400).toString())
                .contains("PND");
        send(post("/api/performance/objectifs"), qui("cep"),
                Map.of("type", "GENERAL", "libelle", "Axe inconnu", "axePnd", "PND-1900-AX9", "motifCorrection", "m"), 400);
        JsonNode og = send(post("/api/performance/objectifs"), qui("cg"),
                Map.of("type", "GENERAL", "libelle", "Objectif général de test", "axePnd", "PND-2025-AX2", "motifCorrection", "m"), 200);
        String ogId = og.get("id").asText();
        send(post("/api/performance/objectifs/" + ogId + "/soumettre"), qui("cg"), Map.of(), 200);
        // CIR-02 : le CPROG est le validateur final ; ni l'auteur ni la DPB ne valident
        send(post("/api/performance/objectifs/" + ogId + "/valider"), qui("cg"), Map.of(), 403);
        send(post("/api/performance/objectifs/" + ogId + "/valider"), qui("dpb"), Map.of(), 403);
        send(post("/api/performance/objectifs/" + ogId + "/valider"), qui("cprog"), Map.of(), 200);
        assertThat(parCode(referentiel().get("objectifs"), og.get("code").asText()).get("etat").asText()).isEqualTo("VALIDE");
        // R-PERF-013 : le CPROG, aussi RPROG du programme 2, ne valide pas ce qu'il a lui-même soumis
        JsonNode ra = send(post("/api/performance/resultats"), qui("cprog"),
                Map.of("libelle", "Résultat de test", "actionId", idAction("2.1"), "motifCorrection", "m"), 200);
        send(post("/api/performance/resultats/" + ra.get("id").asText() + "/soumettre"), qui("cprog"), Map.of(), 200);
        send(post("/api/performance/resultats/" + ra.get("id").asText() + "/valider"), qui("cprog"), Map.of(), 403);
        // Phases pilotées par la DPB ; à partir de la version PLF le référentiel est figé
        send(put("/api/performance/campagnes/" + AN + "/phase"), qui("cprog"), Map.of("phase", "VERSION_PLF"), 403);
        send(put("/api/performance/campagnes/" + AN + "/phase"), qui("dpb"), Map.of("phase", "VERSION_PLF"), 200);
        assertThat(referentiel().get("gel").get("gel").asText()).isEqualTo("FIGE");
        send(post("/api/performance/objectifs"), qui("cep"), Map.of("type", "GENERAL", "libelle", "Création tardive", "motifCorrection", "m"), 409);
        send(put("/api/performance/campagnes/" + AN + "/phase"), qui("dpb"), Map.of("phase", "VERSION_INITIALE"), 200);
    }

    @Test @Order(3)
    void obsolescenceSansSuppression() throws Exception {
        String id = parCode(referentiel().get("indicateurs"), "IND-1.3-1-01").get("id").asText();
        send(post("/api/performance/indicateurs/" + id + "/obsolete"), qui("cep"), Map.of("motif", "Indicateur remplacé"), 400);
        send(post("/api/performance/indicateurs/" + id + "/obsolete"), qui("cep"), Map.of("anneeFinValidite", AN + 1, "motif", "Indicateur remplacé"), 200);
        JsonNode i = parCode(referentiel().get("indicateurs"), "IND-1.3-1-01");
        assertThat(i.get("statut").asText()).isEqualTo("OBSOLETE");
        mvc.perform(delete("/api/performance/indicateurs/" + id).with(qui("cep"))).andExpect(status().is4xxClientError());
        send(post("/api/performance/indicateurs/" + id + "/reactiver"), qui("cep"), Map.of(), 200);
    }

    @Test @Order(4)
    void ciblesPropositionRprogPuisCprog() throws Exception {
        String a13 = idAction("1.3");
        JsonNode cmr = get("/api/performance/cmr/programmes/" + idProgramme("1"), qui("rprog"));
        assertThat(cmr.get("campagne").get("saisieOuverte").asBoolean()).isTrue();
        JsonNode act = parCode(cmr.get("actions"), "1.3");
        // 1.3 (démo) : propositions du RACTION en attente de reprise par le RPROG
        assertThat(act.get("cibles").get("etat").asText()).isEqualTo("PROPOSE");
        assertThat(act.get("droits").get("reprendreCibles").asBoolean()).isTrue();
        String ind = act.get("resultats").get(0).get("indicateurs").get(0).get("id").asText();
        // Le RACTION n'intervient pas sur l'action 1.3 (hors de son périmètre)
        send(put("/api/performance/cmr/actions/" + a13 + "/cibles"), qui("raction"), List.of(Map.of("indicateurId", ind, "n1", 1)), 403);
        // Le RPROG reprend les propositions ; N+3 manquante : la soumission au CPROG est refusée
        Map<String, Object> l = new HashMap<>(Map.of("indicateurId", ind, "reference", 35, "estimeeN", 80, "n1", 120, "n2", 160));
        send(put("/api/performance/cmr/actions/" + a13 + "/cibles"), qui("rprog"), List.of(l), 200);
        JsonNode err = send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/valider"), qui("rprog"), Map.of(), 400);
        assertThat(err.toString()).contains("IND-1.3-1-01");
        l.put("n3", 200);
        send(put("/api/performance/cmr/actions/" + a13 + "/cibles"), qui("rprog"), List.of(l), 200);
        JsonNode e = send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/valider"), qui("rprog"), Map.of(), 200);
        assertThat(e.get("etat").asText()).isEqualTo("SOUMIS");
        assertThat(e.get("prochaineEtape").asText()).contains("CPROG");
        send(put("/api/performance/cmr/actions/" + a13 + "/cibles"), qui("rprog"), List.of(l), 409);
        // Le CGestion renvoie pour correction sans valider
        send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/valider"), qui("cg"), Map.of(), 403);
        send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/retourner"), qui("cg"), Map.of("motif", "Revoir la cible N+1"), 200);
        // Le RPROG saisit et soumet directement au CPROG, validateur final
        assertThat(send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/soumettre"), qui("rprog"), Map.of(), 200).get("etat").asText())
                .isEqualTo("SOUMIS");
        send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/valider"), qui("rprog"), Map.of(), 403);
        assertThat(send(post("/api/performance/cmr/actions/" + a13 + "/CIBLES/valider"), qui("cprog"), Map.of(), 200).get("etat").asText())
                .isEqualTo("VALIDE");

        // 1.1 (démo) : cibles arrêtées par le RPROG, validées par le CPROG
        String a11 = idAction("1.1");
        JsonNode c11 = parCode(get("/api/performance/cmr/programmes/" + idProgramme("1"), qui("cprog")).get("actions"), "1.1");
        assertThat(c11.get("cibles").get("etat").asText()).isEqualTo("SOUMIS");
        assertThat(c11.get("droits").get("validerCibles").asBoolean()).isTrue();
        assertThat(send(post("/api/performance/cmr/actions/" + a11 + "/CIBLES/valider"), qui("cprog"), Map.of(), 200).get("etat").asText())
                .isEqualTo("VALIDE");

        // 1.2 : le RACTION propose (état PROPOSÉ), le RPROG soumet, le CPROG valide
        String a12 = idAction("1.2");
        String i12 = parCode(get("/api/performance/cmr/programmes/" + idProgramme("1"), qui("raction")).get("actions"), "1.2")
                .get("resultats").get(0).get("indicateurs").get(0).get("id").asText();
        send(put("/api/performance/cmr/actions/" + a12 + "/cibles"), qui("raction"), List.of(Map.of("indicateurId", i12, "n1", 20, "n2", 30, "n3", 40)), 200);
        JsonNode c12 = parCode(get("/api/performance/cmr/programmes/" + idProgramme("1"), qui("rprog")).get("actions"), "1.2");
        assertThat(c12.get("resultats").get(0).get("indicateurs").get(0).get("cible").get("propositionN1").decimalValue()).isEqualByComparingTo("20");
        assertThat(send(post("/api/performance/cmr/actions/" + a12 + "/CIBLES/soumettre"), qui("raction"), Map.of(), 200).get("etat").asText())
                .isEqualTo("PROPOSE");
        send(put("/api/performance/cmr/actions/" + a12 + "/cibles"), qui("raction"), List.of(Map.of("indicateurId", i12, "n1", 25)), 409);
        send(post("/api/performance/cmr/actions/" + a12 + "/CIBLES/valider"), qui("cprog"), Map.of(), 403);   // étape du RPROG d'abord
        assertThat(send(post("/api/performance/cmr/actions/" + a12 + "/CIBLES/valider"), qui("rprog"), Map.of(), 200).get("etat").asText())
                .isEqualTo("SOUMIS");
        send(post("/api/performance/cmr/actions/" + a12 + "/CIBLES/valider"), qui("rprog"), Map.of(), 403);
        assertThat(send(post("/api/performance/cmr/actions/" + a12 + "/CIBLES/valider"), qui("cprog"), Map.of(), 200).get("etat").asText())
                .isEqualTo("VALIDE");
        // Les phases de la campagne suivent le calendrier de la DPB
        send(put("/api/performance/campagnes/" + AN + "/phase"), qui("rprog"), Map.of("phase", "VERSION_PLF"), 403);
    }

    @Test @Order(5)
    void suiviTrimestrielEtAppreciation() throws Exception {
        String p1 = idProgramme("1");
        assertThat(get("/api/performance/suivi/programmes/" + p1 + "/versions", qui("cprog")).get("courante").asInt()).isEqualTo(3);
        String a11 = idAction("1.1"), a12 = idAction("1.2");
        JsonNode sp = get("/api/performance/suivi/programmes/" + idProgramme("1"), qui("raction"));
        JsonNode act = parCode(sp.get("actions"), "1.1");
        assertThat(act.get("peutSaisir").asBoolean()).isTrue();
        String i1 = parCode(act.get("indicateurs"), "IND-1.1-1-01").get("id").asText();
        String i2 = parCode(act.get("indicateurs"), "IND-1.1-1-02").get("id").asText();
        // PERF-04 : le réalisé T2 est figé
        send(put("/api/performance/suivi/actions/" + a11), qui("raction"),
                Map.of("indicateurs", List.of(Map.of("indicateurId", i1, "trimestre", 2, "prevu", 80.5, "realise", 99))), 409);
        // PERF-03 : prévisionnel T4 au-delà des crédits ouverts
        send(put("/api/performance/suivi/actions/" + a11), qui("raction"),
                Map.of("budget", List.of(Map.of("trimestre", 4, "categorie", "CP", "montant", 1e15))), 400);
        // AE et CP distincts : un prévisionnel AE au-delà des CP ouverts mais dans les AE ouvertes est accepté, pas en CP
        java.math.BigDecimal cpOuverts = act.get("credits").get("cpOuverts").decimalValue();
        assertThat(act.get("credits").get("aeOuverts").decimalValue()).isGreaterThan(cpOuverts);
        double auDela = cpOuverts.doubleValue() + 1;
        send(put("/api/performance/suivi/actions/" + a11), qui("raction"),
                Map.of("budget", List.of(Map.of("trimestre", 4, "categorie", "AE", "montant", auDela))), 200);
        send(put("/api/performance/suivi/actions/" + a11), qui("raction"),
                Map.of("budget", List.of(Map.of("trimestre", 4, "categorie", "CP", "montant", auDela))), 400);
        // Réalisé T3 sous la cible : la soumission exige une justification (PERF-08, SA-PERF-08)
        send(put("/api/performance/suivi/actions/" + a11), qui("raction"), Map.of("indicateurs", List.of(
                Map.of("indicateurId", i1, "trimestre", 3, "prevu", 82, "realise", 81),
                Map.of("indicateurId", i2, "trimestre", 3, "prevu", 380, "realise", 390))), 200);
        JsonNode err = send(post("/api/performance/suivi/actions/" + a11 + "/soumettre"), qui("raction"), Map.of(), 400);
        assertThat(err.toString()).contains("PERF-08");
        Map<String, Object> v = new HashMap<>(Map.of("indicateurId", i1, "trimestre", 3, "prevu", 82, "realise", 81));
        v.put("commentaireEcart", "Retard de mise en service de deux pylônes");
        send(put("/api/performance/suivi/actions/" + a11), qui("raction"), Map.of("indicateurs", List.of(v)), 200);
        send(post("/api/performance/suivi/actions/" + a11 + "/soumettre"), qui("raction"), Map.of(), 200);
        send(post("/api/performance/suivi/actions/" + a11 + "/valider"), qui("raction"), Map.of(), 403);
        // CIR-05 : le RPROG valide le suivi de son programme ; le CPROG n'intervient pas à cette étape
        send(post("/api/performance/suivi/actions/" + a11 + "/valider"), qui("cprog"), Map.of(), 403);
        JsonNode ok = send(post("/api/performance/suivi/actions/" + a11 + "/valider"), qui("rprog"), Map.of(), 200);
        assertThat(ok.get("etat").get("etat").asText()).isEqualTo("VALIDE");
        JsonNode app = ok.get("appreciation");
        // Teff : IND-1.1-01 progression depuis V0 = (81 − 78) / (82 − 78) = 75 % (poids 2) ;
        //       IND-1.1-02 sans V0, croissant = 390 / 380 = 102,6 % brut, retenu 100 % (plafond) (poids 1) ;
        //       action : (2 × 75 + 100) / 3 = 83,3 % retenu (84,2 % brut) : partiellement efficace
        assertThat(app.get("tauxEfficacite").decimalValue()).isEqualByComparingTo("83.3");
        assertThat(app.get("tauxEfficaciteBrut").decimalValue()).isEqualByComparingTo("84.2");
        assertThat(app.get("efficacite").get("statut").asText()).isEqualTo("ORANGE");
        // Efficience = Teff / Tfin ; rythme d'exécution affiché en contexte, sans couleur, avec Δ = Teff − Tfin
        java.math.BigDecimal tfin = app.get("tauxFinancier").decimalValue();
        assertThat(app.get("indiceEfficience").decimalValue())
                .isEqualByComparingTo(new java.math.BigDecimal("83.3").divide(tfin, java.math.MathContext.DECIMAL64).setScale(2, java.math.RoundingMode.HALF_UP));
        assertThat(app.get("ecartCoherence").decimalValue()).isEqualByComparingTo(new java.math.BigDecimal("83.3").subtract(tfin));
        assertThat(app.get("rythmeExecution").get("statut").isNull()).isTrue();
        assertThat(app.get("rythmeExecution").get("explication").asText()).contains("CP consommés");
        // PERF-11 : indicateur semestriel non saisissable en V3 (action 1.2 soumise : renvoi d'abord)
        send(post("/api/performance/suivi/actions/" + a12 + "/retourner"), qui("cg"), Map.of("motif", "Compléter"), 200);
        String sem = parCode(parCode(get("/api/performance/suivi/programmes/" + idProgramme("1"), qui("raction")).get("actions"), "1.2")
                .get("indicateurs"), "IND-1.2-1-02").get("id").asText();
        send(put("/api/performance/suivi/actions/" + a12), qui("raction"),
                Map.of("indicateurs", List.of(Map.of("indicateurId", sem, "trimestre", 3, "realise", 99))), 400);
        // Synthèse et tableau de bord
        JsonNode s = get("/api/performance/synthese-indicateurs/" + idProgramme("1"), qui("cprog"));
        assertThat(s.get("lignes").size()).isGreaterThanOrEqualTo(6);
        JsonNode tdb = get("/api/performance/tableau-de-bord", qui("cprog"));
        assertThat(tdb.get("suivi")).hasSizeGreaterThanOrEqualTo(2);
        // CG-PERF-06 : le RPROG ouvre la version suivante de son programme, une fois la précédente validée
        String vp = "/api/performance/suivi/programmes/" + p1 + "/versions";
        send(post(vp), qui("dpb"), Map.of(), 403);
        JsonNode vr = get(vp, qui("rprog"));
        assertThat(vr.get("prochaine").asText()).isEqualTo("V4");
        assertThat(vr.get("peutOuvrir").asBoolean()).isFalse();
        assertThat(vr.get("conditions").toString()).contains("1.2");
        assertThat(send(post(vp), qui("rprog"), Map.of(), 409).toString()).contains("V4");
        // Seule V4 se clôture explicitement (CPROG, PO-PERF-07)
        send(post(vp + "/cloturer"), qui("rprog"), Map.of(), 403);
        send(post(vp + "/cloturer"), qui("cprog"), Map.of(), 409);
    }

    @Test @Order(6)
    void creditsAeCpDuCmr() throws Exception {
        JsonNode p = get("/api/performance/cmr/programmes/" + idProgramme("1"), qui("rprog"));
        JsonNode cp = p.get("credits").get(0);
        assertThat(cp.get("aeLfi").decimalValue()).isGreaterThan(cp.get("cpLfi").decimalValue());
        assertThat(cp.get("cpLfi").decimalValue().signum()).isPositive();
        java.math.BigDecimal ae = java.math.BigDecimal.ZERO, cpa = java.math.BigDecimal.ZERO;
        for (JsonNode a : p.get("actions")) {
            ae = ae.add(a.get("credits").get(0).get("aeLfi").decimalValue());
            cpa = cpa.add(a.get("credits").get(0).get("cpLfi").decimalValue());
        }
        assertThat(cp.get("aeLfi").decimalValue()).isEqualByComparingTo(ae);   // programme = somme de ses actions
        assertThat(cp.get("cpLfi").decimalValue()).isEqualByComparingTo(cpa);
        assertThat(p.get("sourceCredits").asText()).isNotBlank();
    }
}
