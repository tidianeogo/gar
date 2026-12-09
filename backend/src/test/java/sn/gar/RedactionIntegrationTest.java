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
 * Scénarios d'acceptation du module Rédaction des documents (spécification v0.2, C.5.11, C.6.11, C.7.11) sur le jeu
 * de démonstration : rédacteur désigné, montants interdits dans le texte, circuits CIR-06 et CIR-07, instantané à la
 * validation et alerte « source modifiée », recueil, gabarits.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Order(2)
class RedactionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    static final int AN = LocalDate.now().getYear();
    static RequestPostProcessor qui(String id) { return SocleIntegrationTest.qui(id, "UTILISATEUR"); }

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

    static JsonNode parCode(JsonNode l, String code) {
        for (JsonNode n : l) if (code.equals(n.get("code").asText())) return n;
        throw new AssertionError(code + " absent");
    }

    static JsonNode section(JsonNode doc, String numero) {
        for (JsonNode s : doc.get("sections")) if (numero.equals(s.get("numero").asText())) return s;
        throw new AssertionError("section " + numero);
    }

    String idDocument(String code) throws Exception { return parCode(get("/api/redaction/documents", qui("cprog")).get("documents"), code).get("id").asText(); }

    String pap1() throws Exception { return idDocument("PAP-" + (AN + 1) + "-P1"); }

    @Test @Order(1)
    void documentsOuvertsDepuisLesGabarits() throws Exception {
        JsonNode l = get("/api/redaction/documents", qui("cprog"));
        assertThat(l.get("campagne").asInt()).isEqualTo(AN);
        // R-DOC-001 : un DPPD, un PAP par programme, un recueil
        assertThat(l.get("documents")).hasSize(4);
        parCode(l.get("documents"), "DPPD-" + (AN + 1) + "-" + (AN + 3));
        parCode(l.get("documents"), "RECUEIL-PAP-" + (AN + 1));
        // Réouverture idempotente, réservée à la DPB
        send(post("/api/redaction/documents/ouvrir?campagne=" + AN), qui("cprog"), Map.of(), 403);
        assertThat(send(post("/api/redaction/documents/ouvrir?campagne=" + AN), qui("dpb"), Map.of(), 200).get("crees")).isEmpty();
        // Un RPROG ne voit que le PAP de son programme (plus le DPPD et le recueil)
        assertThat(get("/api/redaction/documents", qui("rprog")).get("documents")).hasSize(3);
        // Sections répétées par action, attribuées au RACTION par défaut
        JsonNode pap = get("/api/redaction/documents/" + pap1(), qui("rprog"));
        assertThat(section(pap, "4.1").get("profilRedacteur").asText()).isEqualTo("RACTION");
        assertThat(section(pap, "4.1").get("redacteur").asText()).contains("Fall");
        assertThat(section(pap, "5").get("tableaux").get(0).get("code").asText()).isEqualTo("CRE-M212");
        assertThat(section(pap, "5").get("tableaux").get(0).get("donnees").get("disponible").asBoolean()).isTrue();
    }

    @Test @Order(2)
    void redacteurDesigneEtMontantsInterdits() throws Exception {
        JsonNode pap = get("/api/redaction/documents/" + pap1(), qui("rprog"));
        String s3 = section(pap, "3").get("id").asText();
        // R-DOC-003 : seul le rédacteur désigné modifie le texte
        send(put("/api/redaction/sections/" + s3), qui("cg"), Map.of("contenu", "<p>x</p>"), 403);
        // R-DOC-004 / SA-DOC-02 : pas de montant dans le texte
        assertThat(send(put("/api/redaction/sections/" + s3), qui("rprog"),
                Map.of("contenu", "<p>Le programme est doté de 12,5 milliards FCFA.</p>"), 400).toString()).contains("R-DOC-004");
        send(put("/api/redaction/sections/" + s3), qui("rprog"),
                Map.of("contenu", "<p>Les cibles retenues prolongent la tendance observée.</p><script>alert(1)</script>"), 200);
        JsonNode apres = section(get("/api/redaction/documents/" + pap1(), qui("rprog")), "3");
        assertThat(apres.get("contenu").asText()).doesNotContain("script");
        assertThat(apres.get("redigee").asBoolean()).isTrue();
        // Les autres profils commentent
        send(post("/api/redaction/documents/" + pap1() + "/commentaires"), qui("cg"), Map.of("sectionId", s3, "texte", "Préciser le lien avec l'indicateur"), 200);
        send(post("/api/redaction/documents/" + pap1() + "/commentaires"), qui("ractivite"), Map.of("texte", "Contribution du service réseaux"), 200);
    }

    @Test @Order(3)
    void sectionsActionCir06() throws Exception {
        JsonNode pap = get("/api/redaction/documents/" + pap1(), qui("rprog"));
        String raction = section(pap, "4.1").get("redacteurId").asText();
        // Actions sans RACTION affecté : le RPROG réattribue
        for (String n : List.of("4.3", "4.4")) {
            String id = section(pap, n).get("id").asText();
            send(put("/api/redaction/sections/" + id + "/redacteur"), qui("raction"), Map.of("utilisateurId", raction), 403);
            send(put("/api/redaction/sections/" + id + "/redacteur"), qui("rprog"), Map.of("utilisateurId", raction), 200);
            send(put("/api/redaction/sections/" + id), qui("raction"), Map.of("contenu", "<p>Présentation de l'action " + n + ".</p>"), 200);
            send(post("/api/redaction/sections/" + id + "/soumettre"), qui("raction"), Map.of(), 200);
            send(put("/api/redaction/sections/" + id), qui("raction"), Map.of("contenu", "<p>modif</p>"), 409);
        }
        // Le RPROG renvoie puis intègre ; le RACTION n'intègre pas
        String s42 = section(pap, "4.2").get("id").asText();
        send(post("/api/redaction/sections/" + s42 + "/integrer"), qui("raction"), Map.of(), 403);
        send(post("/api/redaction/sections/" + s42 + "/renvoyer"), qui("rprog"), Map.of(), 400);
        send(post("/api/redaction/sections/" + s42 + "/renvoyer"), qui("rprog"), Map.of("motif", "Citer les sites raccordés"), 200);
        send(post("/api/redaction/sections/" + s42 + "/soumettre"), qui("raction"), Map.of(), 200);
        // La file des validations du RPROG contient les sections à intégrer
        assertThat(get("/api/travail/validations", qui("rprog")).toString()).contains("Section action");
        for (String n : List.of("4.2", "4.3", "4.4"))
            send(post("/api/redaction/sections/" + section(pap, n).get("id").asText() + "/integrer"), qui("rprog"), Map.of(), 200);
    }

    /** Fait valider par le CPROG les cibles de toutes les actions du programme 1 (prérequis R-DOC-007). */
    void validerCmrProgramme1() throws Exception {
        String p1 = null;
        for (JsonNode p : get("/api/performance/referentiel", qui("cprog")).get("programmes")) if ("1".equals(p.get("code").asText())) p1 = p.get("id").asText();
        JsonNode cmr = get("/api/performance/cmr/programmes/" + p1, qui("rprog"));
        for (JsonNode a : cmr.get("actions")) {
            String etat = a.get("cibles").get("etat").asText();
            if ("VALIDE".equals(etat)) continue;
            String aid = a.get("id").asText();
            if (!"SOUMIS".equals(etat)) {
                List<Map<String, Object>> l = new ArrayList<>();
                for (JsonNode r : a.get("resultats")) for (JsonNode i : r.get("indicateurs"))
                    l.add(Map.of("indicateurId", i.get("id").asText(), "reference", 1, "estimeeN", 2, "n1", 3, "n2", 4, "n3", 5));
                send(put("/api/performance/cmr/actions/" + aid + "/cibles"), qui("rprog"), l, 200);
                send(post("/api/performance/cmr/actions/" + aid + "/CIBLES/" + ("PROPOSE".equals(etat) ? "valider" : "soumettre")), qui("rprog"), Map.of(), 200);
            }
            send(post("/api/performance/cmr/actions/" + aid + "/CIBLES/valider"), qui("cprog"), Map.of(), 200);
        }
    }

    @Test @Order(4)
    void papSoumisValideFigeCir07() throws Exception {
        String id = pap1();
        // Les sections obligatoires restantes sont rédigées par le RPROG (7 et 8 : tableaux non disponibles, texte de présentation)
        JsonNode pap = get("/api/redaction/documents/" + id, qui("rprog"));
        for (JsonNode s : pap.get("sections"))
            if (!s.get("redigee").asBoolean() && s.get("droits").get("rediger").asBoolean())
                send(put("/api/redaction/sections/" + s.get("id").asText()), qui("rprog"), Map.of("contenu", "<p>Texte de la section " + s.get("numero").asText() + ".</p>"), 200);
        for (JsonNode s : get("/api/redaction/documents/" + id, qui("rprog")).get("sections"))
            if (!s.get("redigee").asBoolean() && "RFIM_DAGE".equals(s.get("profilRedacteur").asText()))
                send(put("/api/redaction/sections/" + s.get("id").asText()), qui("rfim"), Map.of("contenu", "<p>Emplois du programme.</p>"), 200);
        // Le CGestion ne soumet pas ; prérequis : CMR du programme validé (R-DOC-007)
        send(post("/api/redaction/documents/" + id + "/soumettre"), qui("cg"), Map.of(), 403);
        validerCmrProgramme1();
        JsonNode s = send(post("/api/redaction/documents/" + id + "/soumettre"), qui("rprog"), Map.of(), 200);
        assertThat(s.get("statut").asText()).isEqualTo("SOUMIS");
        send(put("/api/redaction/sections/" + section(s, "3").get("id").asText()), qui("rprog"), Map.of("contenu", "<p>y</p>"), 409);
        // Retour pour correction par le CGestion, nouvelle soumission
        send(post("/api/redaction/documents/" + id + "/retourner"), qui("cg"), Map.of("motif", "Compléter la stratégie"), 200);
        send(post("/api/redaction/documents/" + id + "/soumettre"), qui("rprog"), Map.of(), 200);
        // Le RPROG ne valide pas ; le CPROG valide et les tableaux sont figés
        send(post("/api/redaction/documents/" + id + "/valider"), qui("rprog"), Map.of(), 403);
        JsonNode v = send(post("/api/redaction/documents/" + id + "/valider"), qui("cprog"), Map.of(), 200);
        assertThat(v.get("statut").asText()).isEqualTo("VALIDE");
        assertThat(section(v, "5").get("tableaux").get(0).get("fige").asBoolean()).isTrue();
        assertThat(v.get("alertes")).isEmpty();
        // Génération PDF et Word
        byte[] pdf = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/redaction/documents/" + id + "/export?format=pdf").with(qui("cprog")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
        byte[] docx = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/redaction/documents/" + id + "/export?format=docx").with(qui("cprog")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(docx, 0, 2, StandardCharsets.ISO_8859_1)).isEqualTo("PK");
    }

    @Test @Order(5)
    void sourceModifieeDepuisLaValidation() throws Exception {
        // SA-DOC-04 : un complément d'indicateur modifié après la validation ; le PAP reste figé mais signale la section 3
        String a11 = null;
        for (JsonNode p : get("/api/performance/referentiel", qui("cprog")).get("programmes"))
            for (JsonNode a : p.get("actions")) if ("1.1".equals(a.get("code").asText())) a11 = a.get("id").asText();
        JsonNode cmr = get("/api/performance/cmr/programmes/" + get("/api/redaction/documents/" + pap1(), qui("cprog")).get("programmeId").asText(), qui("raction"));
        String ind = null;
        for (JsonNode a : cmr.get("actions")) if ("1.1".equals(a.get("code").asText())) ind = a.get("resultats").get(0).get("indicateurs").get(0).get("id").asText();
        send(put("/api/performance/cmr/actions/" + a11 + "/complements"), qui("raction"),
                List.of(Map.of("indicateurId", ind, "type", "SOURCE_DONNEES", "texte", "Rapports de l'autorité de régulation")), 200);
        JsonNode pap = get("/api/redaction/documents/" + pap1(), qui("cprog"));
        assertThat(pap.get("statut").asText()).isEqualTo("VALIDE");
        assertThat(pap.get("alertes").toString()).contains("CMR-02");
        assertThat(parCode(get("/api/redaction/documents", qui("cprog")).get("documents"), "PAP-" + (AN + 1) + "-P1").get("sourceModifiee").asBoolean()).isTrue();
    }

    @Test @Order(6)
    void recueilEtDppd() throws Exception {
        String recueil = idDocument("RECUEIL-PAP-" + (AN + 1));
        // R-DOC-008 : le PAP du programme 2 n'est pas validé
        send(post("/api/redaction/documents/" + recueil + "/generer"), qui("rprog"), Map.of(), 403);
        assertThat(send(post("/api/redaction/documents/" + recueil + "/generer"), qui("cprog"), Map.of(), 400).toString()).contains("PAP");
        // DPPD en brouillon : le CPROG ne peut pas encore le valider
        String dppd = idDocument("DPPD-" + (AN + 1) + "-" + (AN + 3));
        send(post("/api/redaction/documents/" + dppd + "/valider"), qui("cprog"), Map.of(), 403);
        JsonNode d = get("/api/redaction/documents/" + dppd, qui("cep"));
        assertThat(d.get("controles").toString()).contains("R-DOC-006");
        assertThat(section(d, "4").get("tableaux").get(0).get("donnees").get("lignes").toString()).contains("Total ministère");
    }

    @Test @Order(7)
    void gabaritsVersionnesParLaDpb() throws Exception {
        JsonNode g = get("/api/redaction/gabarits", qui("cprog"));
        assertThat(g.get("peutParametrer").asBoolean()).isFalse();
        assertThat(g.get("catalogue")).hasSizeGreaterThanOrEqualTo(10);
        send(post("/api/redaction/gabarits?type=PAP"), qui("cprog"), Map.of(), 403);
        JsonNode v2 = send(post("/api/redaction/gabarits?type=PAP"), qui("dpb"), Map.of(), 200);
        assertThat(v2.get("statut").asText()).isEqualTo("BROUILLON");
        assertThat(v2.get("version").asInt()).isEqualTo(2);
        String id = v2.get("id").asText();
        send(put("/api/redaction/gabarits/" + id), qui("dpb"), Map.of("sections", List.of(
                Map.of("titre", "Présentation", "nature", "TEXTE", "tableaux", List.of("CMR-01")))), 400);
        send(put("/api/redaction/gabarits/" + id), qui("dpb"), Map.of("sections", List.of(
                Map.of("numero", "1", "titre", "Présentation du programme", "nature", "TEXTE", "profilRedacteur", "RPROG"),
                Map.of("numero", "2", "titre", "Cadre de performance", "nature", "MIXTE", "profilRedacteur", "RPROG", "tableaux", List.of("CMR-01")))), 200);
        JsonNode actif = send(post("/api/redaction/gabarits/" + id + "/activer"), qui("dpb"), Map.of(), 200);
        assertThat(actif.get("statut").asText()).isEqualTo("ACTIF");
        send(put("/api/redaction/gabarits/" + id), qui("dpb"), Map.of("sections", List.of(Map.of("titre", "x", "nature", "TEXTE"))), 409);
        JsonNode liste = get("/api/redaction/gabarits", qui("dpb")).get("gabarits");
        assertThat(parCode(liste, "GAB-PAP-V1").get("statut").asText()).isEqualTo("RETIRE");
        // Les documents déjà ouverts restent attachés à leur version
        assertThat(get("/api/redaction/documents/" + pap1(), qui("cprog")).get("gabarit").asText()).isEqualTo("GAB-PAP-V1");
    }

    @Test @Order(8)
    void historique() throws Exception {
        JsonNode h = get("/api/travail/historique?objet=DOCUMENT", qui("cprog"));
        assertThat(h.size()).isGreaterThan(0);
        assertThat(h.toString()).contains("DOCUMENT_VALIDER");
    }
}
