-- =====================================================================
-- GAR : module Cadre de performance (cahier des charges MS GAR, chapitres 5 et 6)
-- Chaîne : Objectif général › Programme › Objectif spécifique › Action › Résultat attendu › Indicateur.
-- Les programmes, actions et activités sont les nœuds de l'arbre (table noeud) ;
-- leurs pondérations, réalisations physiques et décaissements restent portés par le socle.
-- =====================================================================

-- ---------- Référentiel (objectifs, résultats attendus, indicateurs) ----------
-- Colonnes communes : statut de cycle de vie (ACTIF / OBSOLETE, PERF-06) et état de workflow
-- (BROUILLON / SOUMIS / VALIDE, PERF-13), auteur et validateur tracés (PERF-14).
CREATE TABLE objectif_perf (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID NOT NULL REFERENCES tenant(id),
    code                 VARCHAR(40)  NOT NULL,
    type                 VARCHAR(20)  NOT NULL,             -- GENERAL, SPECIFIQUE
    libelle              VARCHAR(250) NOT NULL,
    programme_id         UUID REFERENCES noeud(id),         -- obligatoire si SPECIFIQUE
    objectif_general_id  UUID REFERENCES objectif_perf(id), -- obligatoire si SPECIFIQUE
    statut               VARCHAR(20)  NOT NULL DEFAULT 'ACTIF',
    annee_fin_validite   INT,
    etat                 VARCHAR(20)  NOT NULL DEFAULT 'BROUILLON',
    auteur_id            UUID REFERENCES utilisateur(id),
    soumis_le            TIMESTAMPTZ,
    valide_par           UUID REFERENCES utilisateur(id),
    valide_le            TIMESTAMPTZ,
    motif                TEXT,
    cree_le              TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, code)
);
CREATE INDEX idx_objectif_programme ON objectif_perf (tenant_id, programme_id);

-- Chaque action d'un programme répond à un objectif spécifique de ce programme.
CREATE TABLE action_objectif (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenant(id),
    action_id    UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    objectif_id  UUID NOT NULL REFERENCES objectif_perf(id),
    UNIQUE (tenant_id, action_id)
);

CREATE TABLE resultat_attendu (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID NOT NULL REFERENCES tenant(id),
    code                 VARCHAR(40)  NOT NULL,
    libelle              VARCHAR(250) NOT NULL,
    action_id            UUID NOT NULL REFERENCES noeud(id),
    statut               VARCHAR(20)  NOT NULL DEFAULT 'ACTIF',
    annee_fin_validite   INT,
    etat                 VARCHAR(20)  NOT NULL DEFAULT 'BROUILLON',
    auteur_id            UUID REFERENCES utilisateur(id),
    soumis_le            TIMESTAMPTZ,
    valide_par           UUID REFERENCES utilisateur(id),
    valide_le            TIMESTAMPTZ,
    motif                TEXT,
    cree_le              TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, code)
);
CREATE INDEX idx_resultat_action ON resultat_attendu (tenant_id, action_id);

CREATE TABLE indicateur (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID NOT NULL REFERENCES tenant(id),
    code                 VARCHAR(40)  NOT NULL,
    libelle              VARCHAR(250) NOT NULL,
    description_longue   TEXT,
    format               VARCHAR(20)  NOT NULL,             -- NOMBRE, POURCENTAGE, DATE (valeurs AAAAMMJJ)
    unite                VARCHAR(40),
    sens_souhaite        VARCHAR(10)  NOT NULL,             -- HAUSSE, BAISSE
    periodicite_mesure   VARCHAR(20)  NOT NULL DEFAULT 'TRIMESTRIELLE', -- TRIMESTRIELLE, SEMESTRIELLE
    poids                NUMERIC(9,4) NOT NULL DEFAULT 1,   -- pondération de l'indicateur dans son action
    resultat_attendu_id  UUID NOT NULL REFERENCES resultat_attendu(id),
    statut               VARCHAR(20)  NOT NULL DEFAULT 'ACTIF',
    annee_fin_validite   INT,
    etat                 VARCHAR(20)  NOT NULL DEFAULT 'BROUILLON',
    auteur_id            UUID REFERENCES utilisateur(id),
    soumis_le            TIMESTAMPTZ,
    valide_par           UUID REFERENCES utilisateur(id),
    valide_le            TIMESTAMPTZ,
    motif                TEXT,
    cree_le              TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, code)
);
CREATE INDEX idx_indicateur_resultat ON indicateur (tenant_id, resultat_attendu_id);

-- ---------- Cadre de mesure des résultats (CMR) ----------
-- Campagne budgétaire N (cibles N+1 à N+3) et sa phase du calendrier.
CREATE TABLE campagne_cmr (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenant(id),
    exercice    INT NOT NULL,
    phase       VARCHAR(30) NOT NULL DEFAULT 'CADRE_STRATEGIQUE', -- CADRE_STRATEGIQUE, VERSION_INITIALE, VERSION_ACTUALISEE, VERSION_PLF, VERSION_LFI
    modifie_le  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, exercice)
);

CREATE TABLE complement_indicateur (
    id             UUID PRIMARY KEY,
    tenant_id      UUID NOT NULL REFERENCES tenant(id),
    indicateur_id  UUID NOT NULL REFERENCES indicateur(id),
    exercice       INT NOT NULL,
    type           VARCHAR(30) NOT NULL,    -- AXE_PND, MODE_CALCUL, METHODE_COLLECTE, SOURCE_DONNEES, PERIODICITE_COLLECTE, RESPONSABLE_COLLECTE
    texte          TEXT NOT NULL,
    UNIQUE (tenant_id, indicateur_id, exercice, type)
);

-- Une ligne par indicateur et par campagne : situation de référence (N-1), estimation N, cibles N+1 à N+3
-- et propositions du RACTION (PO-PERF-05).
CREATE TABLE cible (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID NOT NULL REFERENCES tenant(id),
    indicateur_id      UUID NOT NULL REFERENCES indicateur(id),
    campagne           INT NOT NULL,
    valeur_reference   NUMERIC(20,4),
    valeur_estimee_n   NUMERIC(20,4),
    cible_n1           NUMERIC(20,4),
    cible_n2           NUMERIC(20,4),
    cible_n3           NUMERIC(20,4),
    proposition_n1     NUMERIC(20,4),
    proposition_n2     NUMERIC(20,4),
    proposition_n3     NUMERIC(20,4),
    modifie_le         TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, indicateur_id, campagne)
);

-- ---------- Suivi infra-annuel (versions V0 à V4) ----------
CREATE TABLE version_suivi (
    id            UUID PRIMARY KEY,
    tenant_id     UUID NOT NULL REFERENCES tenant(id),
    exercice      INT NOT NULL,
    numero        INT NOT NULL,              -- 0 à 4
    statut        VARCHAR(20) NOT NULL DEFAULT 'OUVERTE', -- OUVERTE, CLOTUREE
    ouverte_le    TIMESTAMPTZ NOT NULL DEFAULT now(),
    cloturee_le   TIMESTAMPTZ,
    UNIQUE (tenant_id, exercice, numero)
);

-- Valeurs cumulées depuis le début de l'exercice (PERF-10).
CREATE TABLE suivi_indicateur (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID NOT NULL REFERENCES tenant(id),
    indicateur_id      UUID NOT NULL REFERENCES indicateur(id),
    exercice           INT NOT NULL,
    trimestre          INT NOT NULL,          -- 1 à 4
    valeur_prevue      NUMERIC(20,4),
    valeur_realisee    NUMERIC(20,4),
    commentaire_ecart  TEXT,
    modifie_le         TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, indicateur_id, exercice, trimestre)
);

-- Prévisionnel budgétaire cumulé de l'action (AE / CP) par trimestre.
CREATE TABLE prevision_budget (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenant(id),
    action_id   UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    exercice    INT NOT NULL,
    trimestre   INT NOT NULL,
    categorie   VARCHAR(2) NOT NULL,          -- AE, CP
    montant     NUMERIC(20,2) NOT NULL,
    UNIQUE (tenant_id, action_id, exercice, trimestre, categorie)
);

-- État de workflow d'une saisie de l'action : cibles, compléments (par campagne) ou suivi (par version).
CREATE TABLE etat_saisie_perf (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenant(id),
    objet        VARCHAR(20) NOT NULL,        -- CIBLES, COMPLEMENTS, SUIVI
    action_id    UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    exercice     INT NOT NULL,
    version      INT NOT NULL DEFAULT -1,     -- numéro de version de suivi, -1 pour le CMR
    etat         VARCHAR(20) NOT NULL DEFAULT 'BROUILLON',
    auteur_id    UUID REFERENCES utilisateur(id),
    modifie_le   TIMESTAMPTZ,
    soumis_le    TIMESTAMPTZ,
    valide_par   UUID REFERENCES utilisateur(id),
    valide_le    TIMESTAMPTZ,
    motif        TEXT,
    UNIQUE (tenant_id, objet, action_id, exercice, version)
);

-- Instantanés (changement de phase du CMR, passage de version du suivi).
CREATE TABLE historique_perf (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenant(id),
    objet       VARCHAR(20) NOT NULL,         -- CMR, SUIVI
    exercice    INT NOT NULL,
    libelle     VARCHAR(120) NOT NULL,
    donnees     TEXT NOT NULL,                -- JSON
    cree_par    VARCHAR(160),
    cree_le     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_historique_perf ON historique_perf (tenant_id, objet, exercice);
