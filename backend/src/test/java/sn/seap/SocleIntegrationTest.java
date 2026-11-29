package sn.seap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Arrays;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de bout en bout du socle sur une base PostgreSQL réelle et le jeu de démonstration.
 * Les jetons Keycloak sont simulés (même émetteur et mêmes rôles que les vrais).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SocleIntegrationTest {
    static final String ISS_DEMO = "http://localhost:8180/realms/seap-demo";
    static final String ISS_PLATEFORME = "http://localhost:8180/realms/seap-plateforme";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    static RequestPostProcessor qui(String identifiant, String... roles) {
        return quiDans(ISS_DEMO, identifiant, roles);
    }

    static RequestPostProcessor quiDans(String iss, String identifiant, String... roles) {
        return jwt().jwt(j -> j.issuer(iss).subject("sub-" + identifiant).claim("preferred_username", identifiant))
                .authorities(Arrays.stream(roles).map(r -> (org.springframework.security.core.GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r)).toList());
    }

    JsonNode get(String url, RequestPostProcessor u) throws Exception {
        String s = mvc.perform(MockMvcRequestBuildersHelper.get(url).with(u)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return json.readTree(s);
    }

    JsonNode send(MockHttpServletRequestBuilder b, RequestPostProcessor u, Object body, int attendu) throws Exception {
        String s = mvc.perform(b.with(u).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is(attendu)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return s.isBlank() ? null : json.readTree(s);
    }

    static final class MockMvcRequestBuildersHelper {
        static MockHttpServletRequestBuilder get(String u) { return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(u); }
    }

    JsonNode noeud(JsonNode liste, String code) {
        for (JsonNode n : liste) if (code.equals(n.get("code").asText())) return n;
        throw new AssertionError("nœud " + code + " absent");
    }

    String periode(String code) throws Exception {
        for (JsonNode p : get("/api/moi", qui("decideur", "UTILISATEUR")).get("periodes"))
            if (p.get("code").asText().endsWith(code)) return p.get("id").asText();
        throw new AssertionError("période " + code);
    }

    @Test @Order(1)
    void consolidationReprendExempleConception() throws Exception {
        String t3 = periode("T3");
        JsonNode racines = get("/api/noeuds/racines?periodeId=" + t3, qui("decideur", "UTILISATEUR"));
        assertThat(racines).hasSize(2);
        JsonNode p1 = noeud(racines, "1");
        JsonNode actions = get("/api/noeuds/" + p1.get("id").asText() + "/enfants?periodeId=" + t3, qui("decideur", "UTILISATEUR"));
        JsonNode a12 = noeud(actions, "1.2");
        JsonNode acts = get("/api/noeuds/" + a12.get("id").asText() + "/enfants?periodeId=" + t3, qui("decideur", "UTILISATEUR"));
        JsonNode x121 = noeud(acts, "1.2.1").get("conso");
        // § 2.4 : APP 42,1 %, TCB 52,0 %, IEB 0,81 critique
        assertThat(x121.get("appStrategique").decimalValue().doubleValue()).isBetween(42.0, 42.2);
        assertThat(x121.get("tcb").decimalValue().doubleValue()).isEqualTo(52.0);
        assertThat(x121.get("ieb").decimalValue().doubleValue()).isBetween(0.80, 0.82);
        assertThat(x121.get("bandeIeb").asText()).isEqualTo("CRITIQUE");
        // § 2.5 : action 1.2 → APP stratégique 34,8 %, TCB 26,4 %, IEB 1,23
        JsonNode c12 = a12.get("conso");
        assertThat(c12.get("appStrategique").decimalValue().doubleValue()).isBetween(34.7, 34.9);
        assertThat(c12.get("appBudgetaire").decimalValue().doubleValue()).isBetween(32.3, 32.5);
        assertThat(c12.get("tcb").decimalValue().doubleValue()).isEqualTo(26.4);
        assertThat(c12.get("ieb").decimalValue().doubleValue()).isBetween(1.22, 1.24);
    }

    @Test @Order(2)
    void independanceDesDeuxAgents() throws Exception {
        JsonNode taches = get("/api/saisies/taches", qui("agent.physique", "UTILISATEUR"));
        assertThat(taches).isNotEmpty();
        String noeudId = taches.get(0).get("noeudId").asText();
        assertThat(taches.findValuesAsText("type")).containsOnly("AVANCEMENT");
        // l'agent physique ne voit pas les décaissements
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/saisies/decaissement?noeudId=" + noeudId)
                .with(qui("agent.physique", "UTILISATEUR"))).andExpect(status().isForbidden());
        // l'agent financier ne voit pas l'avancement
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/saisies/avancement?noeudId=" + noeudId)
                .with(qui("agent.financier", "UTILISATEUR"))).andExpect(status().isForbidden());
    }

    @Test @Order(3)
    void incompatibiliteBloqueeALAffectation() throws Exception {
        RequestPostProcessor admin = qui("admin.acces", "UTILISATEUR", "ADMIN_ACCES");
        JsonNode us = get("/api/admin/acces/utilisateurs", admin);
        String physique = null;
        for (JsonNode x : us) if ("agent.physique".equals(x.get("identifiant").asText())) physique = x.get("id").asText();
        JsonNode noeuds = get("/api/admin/acces/noeuds", admin);
        String a12 = noeud(noeuds, "1.2").get("id").asText();
        JsonNode r = send(post("/api/admin/acces/affectations"), admin,
                java.util.Map.of("utilisateurId", physique, "role", "AGENT_FINANCIER", "noeudId", a12), 409);
        assertThat(r.get("detail").asText()).contains("Incompatibilité");
        // l'administrateur des accès ne peut pas paramétrer
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/parametrage/parametres").with(admin))
                .andExpect(status().isForbidden());
    }

    @Test @Order(4)
    void circuitDeValidationEtRecalcul() throws Exception {
        String t4 = periode("T4");
        // le responsable d'activité voit les deux déclarations côte à côte
        JsonNode av = get("/api/validations?periodeId=" + t4, qui("resp.activite", "UTILISATEUR"));
        JsonNode item = null;
        for (JsonNode x : av) if ("1.2.1".equals(x.get("code").asText())) item = x;
        assertThat(item).isNotNull();
        assertThat(item.get("peutValiderAvancement").asBoolean()).isTrue();
        String declId = item.get("avancement").get("id").asText();
        // un rejet sans motif est refusé
        send(post("/api/validations"), qui("resp.activite", "UTILISATEUR"),
                java.util.Map.of("objetType", "AVANCEMENT", "objetId", declId, "decision", "REJETE"), 400);
        send(post("/api/validations"), qui("resp.activite", "UTILISATEUR"),
                java.util.Map.of("objetType", "AVANCEMENT", "objetId", declId, "decision", "VALIDE"), 200);
        // l'agent physique ne peut pas valider
        send(post("/api/validations"), qui("agent.physique", "UTILISATEUR"),
                java.util.Map.of("objetType", "AVANCEMENT", "objetId", declId, "decision", "VALIDE"), 403);
        send(post("/api/validations"), qui("resp.action", "UTILISATEUR"),
                java.util.Map.of("objetType", "AVANCEMENT", "objetId", declId, "decision", "VALIDE"), 200);
        // 6 sites sur 12 : APP = 10 + 5 + 65 × 6/12 = 47,5 %
        JsonNode synth = get("/api/tableau-de-bord?periodeId=" + t4, qui("resp.activite", "UTILISATEUR"));
        assertThat(synth.get("titre").asText()).isEqualTo("Portefeuille");
        JsonNode x121 = noeud(synth.get("elements"), "1.2.1");
        assertThat(x121.get("conso").get("appStrategique").decimalValue().doubleValue()).isBetween(47.4, 47.6);
    }

    @Test @Order(5)
    void agentFinancierSaisitEtSoumet() throws Exception {
        String t4 = periode("T4");
        RequestPostProcessor fin = qui("agent.financier", "UTILISATEUR");
        JsonNode taches = get("/api/saisies/taches?periodeId=" + t4, fin);
        String n121 = null;
        for (JsonNode t : taches) if ("1.2.1".equals(t.get("code").asText())) n121 = t.get("noeudId").asText();
        JsonNode dv = get("/api/saisies/decaissement?noeudId=" + n121 + "&periodeId=" + t4, fin);
        JsonNode d = dv.get("declarations").get(0);
        // payé > liquidé : refusé
        send(put("/api/saisies/decaissement"), fin, java.util.Map.of("id", d.get("id").asText(), "noeudId", n121, "periodeId", t4,
                "ligneBudgetId", dv.get("lignes").get(0).get("id").asText(), "montantEngage", 30_000_000, "montantLiquide", 10_000_000,
                "montantPaye", 20_000_000), 400);
        send(put("/api/saisies/decaissement"), fin, java.util.Map.of("id", d.get("id").asText(), "noeudId", n121, "periodeId", t4,
                "ligneBudgetId", dv.get("lignes").get(0).get("id").asText(), "montantEngage", 30_000_000, "montantLiquide", 20_000_000,
                "montantPaye", 20_000_000), 200);
        // v0.2 : 55 % de livrables validés → 275 M payables ; 260 M déjà payés + 20 M → paiement non débloqué
        JsonNode deb = get("/api/saisies/decaissement?noeudId=" + n121 + "&periodeId=" + t4, fin).get("deblocage");
        assertThat(deb.get("partDebloquee").decimalValue().doubleValue()).isEqualTo(55.0);
        JsonNode refus = send(post("/api/saisies/decaissement/" + d.get("id").asText() + "/soumettre"), fin, java.util.Map.of(), 409);
        assertThat(refus.get("detail").asText()).contains("PV de réception du lot 2");
        // le responsable d'action valide le livrable L4 soumis par le responsable d'activité (30 %) → 85 % débloqués
        String l4 = null;
        for (JsonNode l : get("/api/noeuds/" + n121 + "/livrables", qui("resp.action", "UTILISATEUR")).get("livrables"))
            if ("L4".equals(l.get("code").asText())) l4 = l.get("id").asText();
        send(post("/api/livrables/" + l4 + "/decision"), qui("resp.activite", "UTILISATEUR"), java.util.Map.of("decision", "VALIDE"), 403);
        send(post("/api/livrables/" + l4 + "/decision"), qui("resp.action", "UTILISATEUR"), java.util.Map.of("decision", "VALIDE"), 200);
        // débloqué ; reste la pièce comptable exigée au-delà de 10 M (MinIO absent des tests : on relève le seuil)
        send(post("/api/saisies/decaissement/" + d.get("id").asText() + "/soumettre"), fin, java.util.Map.of(), 400);
        send(put("/api/admin/parametrage/parametres/seuil_preuve_decaissement"), qui("admin.fonctionnel", "UTILISATEUR", "ADMIN_FONCTIONNEL"),
                java.util.Map.of("valeur", "50000000"), 200);
        send(post("/api/saisies/decaissement/" + d.get("id").asText() + "/soumettre"), fin, java.util.Map.of(), 200);
        deb = get("/api/saisies/decaissement?noeudId=" + n121 + "&periodeId=" + t4, fin).get("deblocage");
        assertThat(deb.get("partDebloquee").decimalValue().doubleValue()).isEqualTo(85.0);
        assertThat(deb.get("payeCumul").decimalValue().doubleValue()).isEqualTo(280_000_000.0);
    }

    @Test @Order(6)
    void vueAscendanteEtPerimetre() throws Exception {
        JsonNode c = get("/api/contribution", qui("resp.activite", "UTILISATEUR"));
        assertThat(c).isNotEmpty();
        JsonNode chaine = c.get(0);
        assertThat(chaine.get(chaine.size() - 1).get("noeud").get("parentId").isNull()).isTrue();
        // le responsable d'activité ne voit pas le programme 2
        JsonNode racines = get("/api/noeuds/racines", qui("decideur", "UTILISATEUR"));
        String p2 = noeud(racines, "2").get("id").asText();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/noeuds/" + p2).with(qui("resp.activite", "UTILISATEUR")))
                .andExpect(status().isForbidden());
    }

    @Test @Order(7)
    void consolePlateformeCreeUneOrganisation() throws Exception {
        RequestPostProcessor sa = quiDans(ISS_PLATEFORME, "superadmin", "SUPER_ADMIN");
        JsonNode r = send(post("/api/plateforme/organisations"), sa, java.util.Map.of(
                "code", "sonatel-test", "nom", "Entreprise de test", "type", "ENTREPRISE_PRIVEE",
                "adminIdentifiant", "admin.test", "adminEmail", "admin@test.local"), 200);
        assertThat(r.get("organisation").get("realm").asText()).isEqualTo("seap-sonatel-test");
        // le super-administrateur ne lit pas les données métier
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/noeuds/racines").with(sa))
                .andExpect(status().isForbidden());
        // un utilisateur de l'organisation ne peut pas utiliser la console plateforme
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/plateforme/organisations")
                .with(qui("decideur", "UTILISATEUR"))).andExpect(status().isForbidden());
    }

    @Test @Order(8)
    void parametrageEtJournalIntegre() throws Exception {
        RequestPostProcessor af = qui("admin.fonctionnel", "UTILISATEUR", "ADMIN_FONCTIONNEL", "AUDITEUR");
        send(put("/api/admin/parametrage/parametres/seuils_ieb"), af,
                java.util.Map.of("valeur", "{\"haut\":1.05,\"aligne\":1.2,\"vigilance\":0.85}"), 400);
        send(put("/api/admin/parametrage/parametres/seuils_ieb"), af,
                java.util.Map.of("valeur", "{\"haut\":1.10,\"aligne\":0.95,\"vigilance\":0.80}"), 200);
        JsonNode v = get("/api/admin/audit/verifier", af);
        assertThat(v.get("integre").asBoolean()).isTrue();
    }

    // ================================================================ v0.2 : gouvernance et livrables

    JsonNode noeudParCode(String code) throws Exception {
        RequestPostProcessor admin = qui("admin.acces", "UTILISATEUR", "ADMIN_ACCES");
        return noeud(get("/api/admin/acces/noeuds", admin), code);
    }

    @Test @Order(9)
    void regulariteDesComitesAgregeeParSomme() throws Exception {
        RequestPostProcessor dec = qui("decideur", "UTILISATEUR");
        String p1 = noeudParCode("1").get("id").asText(), a12 = noeudParCode("1.2").get("id").asText();
        JsonNode c12 = noeud(get("/api/noeuds/" + p1 + "/enfants", dec), "1.2").get("conso");
        int attendues = 0, conformes = 0;
        for (JsonNode c : get("/api/noeuds/" + a12 + "/comites", dec).get("comites")) {
            attendues += c.get("reunionsAttendues").asInt(); conformes += c.get("reunionsConformes").asInt();
        }
        for (JsonNode e : get("/api/noeuds/" + a12 + "/enfants", dec)) {
            attendues += e.get("conso").get("reunionsAttendues").asInt(); conformes += e.get("conso").get("reunionsConformes").asInt();
        }
        // règle GAR : on additionne numérateurs et dénominateurs, puis on recalcule le taux
        assertThat(attendues).isGreaterThan(0);
        assertThat(c12.get("reunionsAttendues").asInt()).isEqualTo(attendues);
        assertThat(c12.get("reunionsConformes").asInt()).isEqualTo(conformes);
        assertThat(c12.get("tauxRegularite").decimalValue().doubleValue()).isCloseTo(100.0 * conformes / attendues, org.assertj.core.data.Offset.offset(0.01));
        // la réunion d'octobre du comité technique 1.2.1 est tenue sans liste de présence : non conforme
        String x121 = noeudParCode("1.2.1").get("id").asText();
        JsonNode ct = get("/api/noeuds/" + x121 + "/comites", dec).get("comites").get(0);
        boolean octobre = false;
        for (JsonNode r : ct.get("reunions"))
            if (r.get("dateTenue").asText().contains("-10-10")) {
                octobre = true;
                assertThat(r.get("conforme").asBoolean()).isFalse();
                assertThat(r.get("documentsManquants").toString()).contains("LISTE_PRESENCE");
            }
        assertThat(octobre).isTrue();
        // le tableau de bord du portefeuille expose l'indicateur
        JsonNode synth = get("/api/tableau-de-bord", dec);
        assertThat(synth.get("conso").get("reunionsAttendues").asInt()).isGreaterThan(0);
    }

    @Test @Order(10)
    void livrablesPonderesEtSuspensionDesPaiements() throws Exception {
        RequestPostProcessor ra = qui("resp.activite", "UTILISATEUR");
        String x112 = noeudParCode("1.1.2").get("id").asText();
        send(post("/api/noeuds/" + x112 + "/livrables"), ra, java.util.Map.of("libelle", "Rapport d'installation", "poids", 60,
                "echeance", "2030-01-31"), 200);
        // somme des poids > 100 % : refusée
        send(post("/api/noeuds/" + x112 + "/livrables"), ra, java.util.Map.of("libelle", "Trop lourd", "poids", 50), 400);
        String id = null;
        for (JsonNode l : get("/api/noeuds/" + x112 + "/livrables", ra).get("livrables")) id = l.get("id").asText();
        // preuve requise par défaut : soumission refusée sans pièce
        send(post("/api/livrables/" + id + "/soumettre"), ra, java.util.Map.of(), 400);
        send(patch("/api/livrables/" + id), ra, java.util.Map.of("libelle", "Rapport d'installation", "poids", 60, "echeance", "2030-01-31",
                "preuveRequise", false), 200);
        send(post("/api/livrables/" + id + "/soumettre"), ra, java.util.Map.of(), 200);
        send(post("/api/livrables/" + id + "/decision"), qui("resp.action", "UTILISATEUR"), java.util.Map.of("decision", "REJETE"), 400);
        send(post("/api/livrables/" + id + "/decision"), qui("resp.action", "UTILISATEUR"), java.util.Map.of("decision", "VALIDE"), 200);
        JsonNode deb = get("/api/noeuds/" + x112 + "/livrables", ra).get("deblocage");
        assertThat(deb.get("partDebloquee").decimalValue().doubleValue()).isEqualTo(100.0);
        // programme 2 : stratégie échue non validée → paiements suspendus dans toutes ses activités
        String x211 = noeudParCode("2.1.1").get("id").asText();
        JsonNode d2 = get("/api/noeuds/" + x211 + "/livrables", qui("decideur", "UTILISATEUR")).get("deblocage");
        assertThat(d2.get("suspendu").asBoolean()).isTrue();
        assertThat(d2.get("blocages").get(0).asText()).contains("Stratégie nationale des données");
        // indicateur de livrables consolidé et alerte de retard
        JsonNode p2 = noeud(get("/api/noeuds/racines", qui("decideur", "UTILISATEUR")), "2");
        assertThat(p2.get("conso").get("nbLivrablesRetard").asInt()).isGreaterThanOrEqualTo(1);
        JsonNode alertes = get("/api/alertes", qui("decideur", "UTILISATEUR"));
        assertThat(alertes.findValuesAsText("code")).contains("LIVRABLE_EN_RETARD");
    }

    @Test @Order(11)
    void comiteAuBonNiveauEtReunionTenue() throws Exception {
        RequestPostProcessor ra = qui("resp.activite", "UTILISATEUR");
        String a11 = noeudParCode("1.1").get("id").asText(), x112 = noeudParCode("1.1.2").get("id").asText();
        // un comité technique se rattache à une activité, pas à une action
        send(post("/api/noeuds/" + a11 + "/comites"), ra, java.util.Map.of("typeCode", "TECHNIQUE"), 400);
        JsonNode c = send(post("/api/noeuds/" + x112 + "/comites"), ra, java.util.Map.of("typeCode", "TECHNIQUE", "frequenceMois", 2), 200);
        String comite = c.get("id").asText();
        String r = send(post("/api/comites/" + comite + "/reunions"), ra, java.util.Map.of("datePrevue", java.time.LocalDate.now().toString()), 200)
                .get("id").asText();
        send(patch("/api/reunions/" + r), ra, java.util.Map.of("statut", "TENUE", "dateTenue", java.time.LocalDate.now().plusDays(3).toString()), 400);
        send(patch("/api/reunions/" + r), ra, java.util.Map.of("statut", "TENUE"), 200);
        JsonNode cs = get("/api/noeuds/" + x112 + "/comites", ra).get("comites").get(0);
        assertThat(cs.get("frequenceMois").asInt()).isEqualTo(2);
        assertThat(cs.get("reunions").get(0).get("conforme").asBoolean()).isFalse(); // documents obligatoires absents
        // l'agent physique ne gère pas les comités
        send(post("/api/noeuds/" + x112 + "/comites"), qui("agent.physique", "UTILISATEUR"), java.util.Map.of("typeCode", "TECHNIQUE"), 403);
    }

    @Test @Order(12)
    void typesDeComitesParametrables() throws Exception {
        RequestPostProcessor af = qui("admin.fonctionnel", "UTILISATEUR", "ADMIN_FONCTIONNEL", "AUDITEUR");
        JsonNode types = get("/api/admin/parametrage/types-comites", af);
        assertThat(types.findValuesAsText("code")).contains("PILOTAGE", "PROJET", "TECHNIQUE");
        String tech = null;
        for (JsonNode t : types) if ("TECHNIQUE".equals(t.get("code").asText())) tech = t.get("id").asText();
        JsonNode m = send(put("/api/admin/parametrage/types-comites/" + tech), af, java.util.Map.of("frequenceMois", 2,
                "documentsObligatoires", java.util.List.of("COMPTE_RENDU")), 200);
        assertThat(m.get("frequenceMois").asInt()).isEqualTo(2);
        send(put("/api/admin/parametrage/types-comites/" + tech), af, java.util.Map.of("frequenceMois", 13), 400);
        // un utilisateur métier ne paramètre pas
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/parametrage/types-comites")
                .with(qui("decideur", "UTILISATEUR"))).andExpect(status().isForbidden());
    }

    @Test @Order(13)
    void reouvertureReserveeAuResponsableAvecMotif() throws Exception {
        RequestPostProcessor ra = qui("resp.activite", "UTILISATEUR");
        RequestPostProcessor ap = qui("agent.physique", "UTILISATEUR");
        String x = noeudParCode("1.1.2").get("id").asText();
        assertThat(get("/api/noeuds/" + x, ra).get("noeud").get("statut").asText()).isEqualTo("EN_COURS");
        // transitions hors cycle refusées côté serveur
        send(patch("/api/noeuds/" + x), ra, java.util.Map.of("statut", "BROUILLON"), 409);
        send(patch("/api/noeuds/" + x), ap, java.util.Map.of("statut", "CLOS"), 403);
        send(patch("/api/noeuds/" + x), ra, java.util.Map.of("statut", "CLOS"), 200);
        // réouverture : motif obligatoire, réservée aux responsables
        send(patch("/api/noeuds/" + x), ra, java.util.Map.of("statut", "EN_COURS"), 400);
        send(patch("/api/noeuds/" + x), ra, java.util.Map.of("statut", "EN_COURS", "motif", "  "), 400);
        send(patch("/api/noeuds/" + x), ap, java.util.Map.of("statut", "EN_COURS", "motif", "Reprise"), 403);
        send(patch("/api/noeuds/" + x), ra, java.util.Map.of("statut", "EN_COURS", "motif", "Réserves levées après réception"), 200);
        assertThat(get("/api/noeuds/" + x, ra).get("noeud").get("statut").asText()).isEqualTo("EN_COURS");
        JsonNode journal = get("/api/admin/audit/journal", qui("admin.fonctionnel", "UTILISATEUR", "ADMIN_FONCTIONNEL", "AUDITEUR"));
        assertThat(journal.toString()).contains("NOEUD_ROUVERT").contains("Réserves levées après réception");
    }
}
