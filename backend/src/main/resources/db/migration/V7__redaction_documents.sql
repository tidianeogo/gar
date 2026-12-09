-- =====================================================================
-- GAR : module Rédaction des documents (spécification MS GAR v0.2, fiches C.5 à C.7, B.10)
-- Gabarits versionnés par la DPB ; DPPD (ministère), PAP (programme) et recueil des PAP
-- instanciés depuis le gabarit actif ; sections attribuées ; tableaux référencés vivants
-- puis figés (instantané) à la validation ; commentaires et piste d'audit.
-- =====================================================================

CREATE TABLE gabarit (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenant(id),
    code            VARCHAR(40)  NOT NULL,
    type_document   VARCHAR(20)  NOT NULL,              -- DPPD, PAP, RECUEIL_PAP
    version         INT          NOT NULL,
    campagne_debut  INT          NOT NULL,
    statut          VARCHAR(20)  NOT NULL DEFAULT 'BROUILLON', -- BROUILLON, ACTIF, RETIRE
    cree_le         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    active_le       TIMESTAMPTZ,
    UNIQUE (tenant_id, code),
    UNIQUE (tenant_id, type_document, version)
);

CREATE TABLE section_gabarit (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID NOT NULL REFERENCES tenant(id),
    gabarit_id           UUID NOT NULL REFERENCES gabarit(id) ON DELETE CASCADE,
    ordre                INT          NOT NULL,
    numero               VARCHAR(10)  NOT NULL,
    titre                VARCHAR(150) NOT NULL,
    nature               VARCHAR(10)  NOT NULL,          -- TEXTE, TABLEAU, MIXTE
    obligatoire          BOOLEAN      NOT NULL DEFAULT true,
    repetition           VARCHAR(20)  NOT NULL DEFAULT 'AUCUNE', -- AUCUNE, PAR_ACTION, PAR_PROGRAMME
    profil_redacteur     VARCHAR(20),                    -- rôle métier par défaut (null : sans rédacteur)
    tableaux_predefinis  VARCHAR(200),                   -- codes du catalogue séparés par des virgules
    consigne             TEXT
);
CREATE INDEX idx_section_gabarit ON section_gabarit (tenant_id, gabarit_id, ordre);

CREATE TABLE document_gar (
    id                  UUID PRIMARY KEY,
    tenant_id           UUID NOT NULL REFERENCES tenant(id),
    code                VARCHAR(60)  NOT NULL,
    type_document       VARCHAR(20)  NOT NULL,
    gabarit_id          UUID NOT NULL REFERENCES gabarit(id),
    campagne            INT          NOT NULL,
    programme_id        UUID REFERENCES noeud(id),       -- PAP seulement
    phase               VARCHAR(40)  NOT NULL,
    statut              VARCHAR(20)  NOT NULL DEFAULT 'BROUILLON', -- BROUILLON, SOUMIS, VALIDE, TRANSMIS, VERROUILLE
    soumis_par          UUID REFERENCES utilisateur(id),
    soumis_le           TIMESTAMPTZ,
    valide_par          UUID REFERENCES utilisateur(id),
    valide_le           TIMESTAMPTZ,
    transmis_le         TIMESTAMPTZ,
    motif               TEXT,
    cree_le             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, code)
);
-- R-DOC-001 : un DPPD et un recueil par ministère et par campagne, un PAP par programme et par campagne.
CREATE UNIQUE INDEX ux_document_ministere ON document_gar (tenant_id, type_document, campagne) WHERE programme_id IS NULL;
CREATE UNIQUE INDEX ux_document_programme ON document_gar (tenant_id, type_document, campagne, programme_id) WHERE programme_id IS NOT NULL;

CREATE TABLE section_document (
    id                  UUID PRIMARY KEY,
    tenant_id           UUID NOT NULL REFERENCES tenant(id),
    document_id         UUID NOT NULL REFERENCES document_gar(id) ON DELETE CASCADE,
    section_gabarit_id  UUID NOT NULL REFERENCES section_gabarit(id),
    ordre               INT          NOT NULL,
    numero              VARCHAR(20)  NOT NULL,
    titre               VARCHAR(250) NOT NULL,
    noeud_id            UUID REFERENCES noeud(id),        -- action ou programme d'une section répétée
    redacteur_id        UUID REFERENCES utilisateur(id),
    profil_redacteur    VARCHAR(20),
    contenu             TEXT,
    statut              VARCHAR(20)  NOT NULL DEFAULT 'NON_COMMENCEE', -- NON_COMMENCEE, BROUILLON, SOUMISE, INTEGREE
    a_relire            BOOLEAN      NOT NULL DEFAULT false,
    signalement         TEXT,
    modifie_par         UUID REFERENCES utilisateur(id),
    modifie_le          TIMESTAMPTZ
);
CREATE INDEX idx_section_document ON section_document (tenant_id, document_id, ordre);

CREATE TABLE tableau_document (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenant(id),
    section_id      UUID NOT NULL REFERENCES section_document(id) ON DELETE CASCADE,
    ordre           INT          NOT NULL,
    code_catalogue  VARCHAR(20)  NOT NULL,
    parametres      TEXT,
    lu_le           TIMESTAMPTZ,
    version_source  VARCHAR(120),
    empreinte       VARCHAR(64),                          -- empreinte des données lues en dernier
    instantane      TEXT,                                 -- données figées à la validation (JSON)
    instantane_le   TIMESTAMPTZ,
    empreinte_instantane VARCHAR(64)
);
CREATE INDEX idx_tableau_section ON tableau_document (tenant_id, section_id, ordre);

CREATE TABLE commentaire_document (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenant(id),
    document_id     UUID NOT NULL REFERENCES document_gar(id) ON DELETE CASCADE,
    section_id      UUID REFERENCES section_document(id) ON DELETE CASCADE,
    auteur_id       UUID REFERENCES utilisateur(id),
    auteur          VARCHAR(200),
    casquette       VARCHAR(40),
    texte           TEXT         NOT NULL,
    statut          VARCHAR(10)  NOT NULL DEFAULT 'OUVERT', -- OUVERT, TRAITE
    evenement       VARCHAR(40),                            -- SOUMISSION, VALIDATION, RETOUR_CORRECTION…
    cree_le         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_commentaire_document ON commentaire_document (tenant_id, document_id, cree_le);

-- ---------- Remplaçant local du MS Crédits pour la programmation N+1 à N+3 ----------
-- Ventilation DPPD et tableau budgétaire détaillé (TBD) par action : base (LFI reconduite) et mesures
-- nouvelles, en AE et CP, avec la justification des variations et l'état du TBD. Lu par les tableaux
-- CRE-T11, CRE-M212 et CRE-M213 en attendant l'interface IF-CRE-02.
CREATE TABLE source_credits_programmation (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenant(id),
    action_id       UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    exercice        INT           NOT NULL,
    ae_base         NUMERIC(20,2) NOT NULL DEFAULT 0,
    cp_base         NUMERIC(20,2) NOT NULL DEFAULT 0,
    ae_mesures      NUMERIC(20,2) NOT NULL DEFAULT 0,
    cp_mesures      NUMERIC(20,2) NOT NULL DEFAULT 0,
    justification   TEXT,
    statut_tbd      VARCHAR(20)   NOT NULL DEFAULT 'BROUILLON', -- BROUILLON, SOUMIS, VALIDE
    modifie_le      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, action_id, exercice)
);
