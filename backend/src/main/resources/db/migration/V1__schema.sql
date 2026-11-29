-- =====================================================================
-- SEAP : schéma initial (socle v0.1)
-- Toutes les tables métier portent tenant_id (organisation).
-- Le filtrage par organisation est assuré par Hibernate (@TenantId)
-- et doublé, en production, par la sécurité au niveau ligne (V3).
-- =====================================================================

-- ---------- Plateforme ----------
CREATE TABLE tenant (
    id               UUID PRIMARY KEY,
    code             VARCHAR(40)  NOT NULL UNIQUE,
    nom              VARCHAR(200) NOT NULL,
    type             VARCHAR(30)  NOT NULL,          -- ADMINISTRATION_PUBLIQUE, ENTREPRISE_PUBLIQUE, ENTREPRISE_PRIVEE, ONG
    mode_isolement   VARCHAR(20)  NOT NULL DEFAULT 'MUTUALISE', -- MUTUALISE, BASE_DEDIEE, INSTANCE_DEDIEE
    realm_keycloak   VARCHAR(80)  NOT NULL UNIQUE,
    tenant_parent_id UUID REFERENCES tenant(id),
    devise           VARCHAR(3)   NOT NULL DEFAULT 'XOF',
    statut           VARCHAR(20)  NOT NULL DEFAULT 'ACTIF',  -- ACTIF, SUSPENDU
    quota_utilisateurs INT        NOT NULL DEFAULT 2000,
    cree_le          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------- Paramétrage ----------
CREATE TABLE parametre (
    id         UUID PRIMARY KEY,
    tenant_id  UUID NOT NULL REFERENCES tenant(id),
    cle        VARCHAR(80) NOT NULL,
    valeur     TEXT NOT NULL,                       -- JSON
    version    INT  NOT NULL DEFAULT 1,
    effet_du   DATE NOT NULL DEFAULT CURRENT_DATE,
    modifie_par VARCHAR(120),
    modifie_le TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, cle)
);

CREATE TABLE niveau (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenant(id),
    rang         INT  NOT NULL,
    code         VARCHAR(40)  NOT NULL,
    libelle      VARCHAR(80)  NOT NULL,
    libelle_pluriel VARCHAR(80) NOT NULL,
    porte_saisie BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (tenant_id, rang)
);

CREATE TABLE modele_phasage (
    id        UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    code      VARCHAR(40)  NOT NULL,
    libelle   VARCHAR(120) NOT NULL,
    actif     BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (tenant_id, code)
);

CREATE TABLE phase_modele (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenant(id),
    modele_id   UUID NOT NULL REFERENCES modele_phasage(id) ON DELETE CASCADE,
    rang        INT  NOT NULL,
    etape       VARCHAR(20)  NOT NULL,            -- PREPARATION, REALISATION
    code        VARCHAR(10)  NOT NULL,            -- P1..P4
    libelle     VARCHAR(160) NOT NULL,
    poids_defaut NUMERIC(7,4) NOT NULL
);

CREATE TABLE periode (
    id             UUID PRIMARY KEY,
    tenant_id      UUID NOT NULL REFERENCES tenant(id),
    type           VARCHAR(20) NOT NULL,          -- MOIS, TRIMESTRE, SEMESTRE, ANNEE
    code           VARCHAR(20) NOT NULL,          -- ex. 2026-T3
    libelle        VARCHAR(60) NOT NULL,
    debut          DATE NOT NULL,
    fin            DATE NOT NULL,
    limite_saisie  DATE NOT NULL,
    statut         VARCHAR(20) NOT NULL DEFAULT 'OUVERTE', -- PREVUE, OUVERTE, EN_VALIDATION, CLOTUREE
    UNIQUE (tenant_id, code)
);

CREATE TABLE incompatibilite (
    id        UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    role_a    VARCHAR(40) NOT NULL,
    role_b    VARCHAR(40) NOT NULL,
    portee    VARCHAR(20) NOT NULL DEFAULT 'MEME_NOEUD',  -- MEME_NOEUD, GLOBAL
    motif     VARCHAR(200)
);

-- ---------- Accès et hiérarchie ----------
CREATE TABLE unite_org (
    id        UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    parent_id UUID REFERENCES unite_org(id),
    code      VARCHAR(40)  NOT NULL,
    libelle   VARCHAR(200) NOT NULL,
    chemin    VARCHAR(2000) NOT NULL,              -- chemin matérialisé /id1/id2/
    UNIQUE (tenant_id, code)
);
CREATE INDEX idx_unite_org_chemin ON unite_org (tenant_id, chemin varchar_pattern_ops);

CREATE TABLE utilisateur (
    id            UUID PRIMARY KEY,
    tenant_id     UUID NOT NULL REFERENCES tenant(id),
    keycloak_sub  VARCHAR(80),
    identifiant   VARCHAR(120) NOT NULL,
    email         VARCHAR(200),
    prenom        VARCHAR(100),
    nom           VARCHAR(100),
    fonction      VARCHAR(160),
    unite_org_id  UUID REFERENCES unite_org(id),
    superieur_id  UUID REFERENCES utilisateur(id),
    roles_modules VARCHAR(300),                    -- rôles de realm Keycloak (ADMIN_ACCES, ...), copie pour contrôle
    statut        VARCHAR(20) NOT NULL DEFAULT 'ACTIF',  -- ACTIF, EN_ATTENTE, DESACTIVE
    derniere_connexion TIMESTAMPTZ,
    cree_le       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, identifiant)
);
CREATE UNIQUE INDEX uq_utilisateur_sub ON utilisateur (tenant_id, keycloak_sub) WHERE keycloak_sub IS NOT NULL;

-- ---------- Chaîne des résultats ----------
CREATE TABLE noeud (
    id                UUID PRIMARY KEY,
    tenant_id         UUID NOT NULL REFERENCES tenant(id),
    parent_id         UUID REFERENCES noeud(id),
    niveau_id         UUID NOT NULL REFERENCES niveau(id),
    code              VARCHAR(40)  NOT NULL,
    libelle           VARCHAR(300) NOT NULL,
    description       TEXT,
    type_resultat     VARCHAR(20),                 -- IMPACT, OUTCOME, OUTPUT, ACTIVITE
    poids_strategique NUMERIC(9,4) NOT NULL DEFAULT 1,
    modele_phasage_id UUID REFERENCES modele_phasage(id),
    unite_org_id      UUID REFERENCES unite_org(id),
    debut_prevu       DATE,
    fin_prevue        DATE,
    statut            VARCHAR(20) NOT NULL DEFAULT 'BROUILLON', -- BROUILLON, PLANIFIE, EN_COURS, CLOS
    chemin            VARCHAR(2000) NOT NULL,
    profondeur        INT NOT NULL,
    version           INT NOT NULL DEFAULT 0,
    cree_par          VARCHAR(120),
    cree_le           TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, code)
);
CREATE INDEX idx_noeud_parent ON noeud (tenant_id, parent_id);
CREATE INDEX idx_noeud_chemin ON noeud (tenant_id, chemin varchar_pattern_ops);

CREATE TABLE phase_noeud (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenant(id),
    noeud_id        UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    phase_modele_id UUID REFERENCES phase_modele(id),
    rang            INT NOT NULL,
    code            VARCHAR(10)  NOT NULL,
    libelle         VARCHAR(160) NOT NULL,
    poids           NUMERIC(7,4) NOT NULL,          -- en %, somme = 100 par nœud
    debut_prevu     DATE,
    fin_prevue      DATE
);
CREATE INDEX idx_phase_noeud ON phase_noeud (noeud_id);

CREATE TABLE jalon (
    id               UUID PRIMARY KEY,
    tenant_id        UUID NOT NULL REFERENCES tenant(id),
    phase_noeud_id   UUID NOT NULL REFERENCES phase_noeud(id) ON DELETE CASCADE,
    libelle          VARCHAR(200) NOT NULL,
    poids_dans_phase NUMERIC(7,4) NOT NULL,         -- en %, somme = 100 par phase
    date_prevue      DATE,
    preuve_requise   BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE INDEX idx_jalon_phase ON jalon (phase_noeud_id);

CREATE TABLE ligne_budget (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID NOT NULL REFERENCES tenant(id),
    noeud_id           UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    exercice           INT NOT NULL,
    libelle            VARCHAR(200) NOT NULL,
    source_financement VARCHAR(120) NOT NULL DEFAULT 'Budget propre',
    montant_initial    NUMERIC(20,2) NOT NULL,
    montant_revise     NUMERIC(20,2) NOT NULL
);
CREATE INDEX idx_ligne_budget_noeud ON ligne_budget (noeud_id);

-- ---------- Affectations (rôle sur un nœud) ----------
CREATE TABLE affectation (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID NOT NULL REFERENCES tenant(id),
    utilisateur_id     UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    role               VARCHAR(40) NOT NULL,
    noeud_id           UUID REFERENCES noeud(id) ON DELETE CASCADE,   -- NULL = toute l'organisation
    inclut_descendants BOOLEAN NOT NULL DEFAULT TRUE,
    debut              DATE NOT NULL DEFAULT CURRENT_DATE,
    fin                DATE,
    cree_le            TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_affectation_user ON affectation (tenant_id, utilisateur_id);
CREATE INDEX idx_affectation_noeud ON affectation (tenant_id, noeud_id);

-- ---------- Saisies ----------
CREATE TABLE decl_avancement (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenant(id),
    noeud_id     UUID NOT NULL REFERENCES noeud(id),
    periode_id   UUID NOT NULL REFERENCES periode(id),
    agent_id     UUID NOT NULL REFERENCES utilisateur(id),
    statut       VARCHAR(20) NOT NULL DEFAULT 'BROUILLON',
    version      INT NOT NULL DEFAULT 1,
    remplace_id  UUID REFERENCES decl_avancement(id),
    commentaire  TEXT,
    app_declare  NUMERIC(7,4),
    soumise_le   TIMESTAMPTZ,
    cree_le      TIMESTAMPTZ NOT NULL DEFAULT now(),
    modifie_le   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_decl_av ON decl_avancement (tenant_id, noeud_id, periode_id);

CREATE TABLE ligne_avancement (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenant(id),
    decl_id         UUID NOT NULL REFERENCES decl_avancement(id) ON DELETE CASCADE,
    phase_noeud_id  UUID NOT NULL REFERENCES phase_noeud(id),
    taux_achevement NUMERIC(7,4) NOT NULL,          -- 0..100
    mode            VARCHAR(10) NOT NULL DEFAULT 'ESTIME'  -- ESTIME, JALONS
);

CREATE TABLE jalon_franchi (
    id        UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    decl_id   UUID NOT NULL REFERENCES decl_avancement(id) ON DELETE CASCADE,
    jalon_id  UUID NOT NULL REFERENCES jalon(id)
);

CREATE TABLE decl_decaissement (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID NOT NULL REFERENCES tenant(id),
    noeud_id             UUID NOT NULL REFERENCES noeud(id),
    periode_id           UUID NOT NULL REFERENCES periode(id),
    ligne_budget_id      UUID REFERENCES ligne_budget(id),
    agent_id             UUID NOT NULL REFERENCES utilisateur(id),
    montant_engage       NUMERIC(20,2) NOT NULL DEFAULT 0,
    montant_liquide      NUMERIC(20,2) NOT NULL DEFAULT 0,
    montant_paye         NUMERIC(20,2) NOT NULL DEFAULT 0,
    reference_comptable  VARCHAR(120),
    statut               VARCHAR(20) NOT NULL DEFAULT 'BROUILLON',
    version              INT NOT NULL DEFAULT 1,
    remplace_id          UUID REFERENCES decl_decaissement(id),
    commentaire          TEXT,
    soumise_le           TIMESTAMPTZ,
    cree_le              TIMESTAMPTZ NOT NULL DEFAULT now(),
    modifie_le           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_decl_dec ON decl_decaissement (tenant_id, noeud_id, periode_id);

CREATE TABLE validation (
    id            UUID PRIMARY KEY,
    tenant_id     UUID NOT NULL REFERENCES tenant(id),
    objet_type    VARCHAR(20) NOT NULL,              -- AVANCEMENT, DECAISSEMENT
    objet_id      UUID NOT NULL,
    etape         INT NOT NULL,
    validateur_id UUID NOT NULL REFERENCES utilisateur(id),
    decision      VARCHAR(20) NOT NULL,              -- VALIDE, REJETE, A_COMPLETER, CONTESTE
    motif         TEXT,
    horodatage    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_validation_objet ON validation (objet_type, objet_id);

CREATE TABLE piece (
    id                UUID PRIMARY KEY,
    tenant_id         UUID NOT NULL REFERENCES tenant(id),
    objet_type        VARCHAR(20) NOT NULL,
    objet_id          UUID NOT NULL,
    nom_fichier       VARCHAR(255) NOT NULL,
    type_mime         VARCHAR(120),
    taille            BIGINT,
    cle_stockage      VARCHAR(500) NOT NULL,
    empreinte_sha256  VARCHAR(64),
    latitude          NUMERIC(10,7),
    longitude         NUMERIC(10,7),
    depose_par        UUID REFERENCES utilisateur(id),
    depose_le         TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_piece_objet ON piece (objet_type, objet_id);

-- ---------- Consolidation (lecture précalculée) ----------
CREATE TABLE consolidation (
    id                  UUID PRIMARY KEY,
    tenant_id           UUID NOT NULL REFERENCES tenant(id),
    noeud_id            UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    periode_id          UUID NOT NULL REFERENCES periode(id),
    app_strategique     NUMERIC(9,4),
    app_budgetaire      NUMERIC(9,4),
    app_prevu           NUMERIC(9,4),
    budget_reference    NUMERIC(20,2) NOT NULL DEFAULT 0,
    montant_engage      NUMERIC(20,2) NOT NULL DEFAULT 0,
    montant_liquide     NUMERIC(20,2) NOT NULL DEFAULT 0,
    montant_paye        NUMERIC(20,2) NOT NULL DEFAULT 0,
    montant_consomme    NUMERIC(20,2) NOT NULL DEFAULT 0,
    tcb                 NUMERIC(9,4),
    ieb                 NUMERIC(9,4),
    bande_ieb           VARCHAR(20),                 -- A_VERIFIER, ALIGNE, VIGILANCE, CRITIQUE, NON_APPLICABLE
    completude_saisie   NUMERIC(7,4),
    nb_saisies_attendues INT NOT NULL DEFAULT 0,
    nb_saisies_recues   INT NOT NULL DEFAULT 0,
    nb_enfants          INT NOT NULL DEFAULT 0,
    nb_enfants_en_alerte INT NOT NULL DEFAULT 0,
    version_calcul      INT NOT NULL DEFAULT 1,
    calcule_le          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (noeud_id, periode_id)
);
CREATE INDEX idx_conso_periode ON consolidation (tenant_id, periode_id);

CREATE TABLE alerte (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenant(id),
    noeud_id    UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    periode_id  UUID NOT NULL REFERENCES periode(id),
    code_regle  VARCHAR(40) NOT NULL,
    gravite     VARCHAR(20) NOT NULL,                -- CRITIQUE, VIGILANCE, A_VERIFIER
    message     VARCHAR(500) NOT NULL,
    statut      VARCHAR(20) NOT NULL DEFAULT 'OUVERTE', -- OUVERTE, PRISE_EN_CHARGE, CLOSE
    commentaire TEXT,
    cree_le     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (noeud_id, periode_id, code_regle)
);
CREATE INDEX idx_alerte_tenant ON alerte (tenant_id, statut);

-- ---------- Journal d'audit chaîné ----------
CREATE TABLE journal_audit (
    id          BIGSERIAL PRIMARY KEY,
    tenant_id   UUID,
    acteur      VARCHAR(160),
    action      VARCHAR(60) NOT NULL,
    objet_type  VARCHAR(40),
    objet_id    VARCHAR(60),
    details     TEXT,
    horodatage  TIMESTAMPTZ NOT NULL DEFAULT now(),
    hash_precedent VARCHAR(64),
    hash_chaine VARCHAR(64) NOT NULL
);
CREATE INDEX idx_audit_tenant ON journal_audit (tenant_id, id DESC);
