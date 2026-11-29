-- =====================================================================
-- SEAP v0.2 : gouvernance (comités, réunions, régularité) et livrables
-- (pondérés, conditionnant le déblocage des paiements).
-- V1 n'est pas modifiée.
-- =====================================================================

-- ---------- Types de comités (paramétrage) ----------
CREATE TABLE type_comite (
    id                     UUID PRIMARY KEY,
    tenant_id              UUID NOT NULL REFERENCES tenant(id),
    code                   VARCHAR(40)  NOT NULL,          -- PILOTAGE, PROJET, TECHNIQUE…
    libelle                VARCHAR(120) NOT NULL,
    niveau_rang            INT          NOT NULL,          -- rang du niveau de l'arbre (1 = Programme…)
    frequence_mois         INT          NOT NULL,          -- 1 mensuel, 3 trimestriel, 6 semestriel, 12 annuel
    documents_obligatoires VARCHAR(500) NOT NULL DEFAULT 'COMPTE_RENDU',  -- codes séparés par des virgules
    delai_cr_jours         INT          NOT NULL DEFAULT 15,               -- 0 = pas de délai
    actif                  BOOLEAN      NOT NULL DEFAULT TRUE,
    UNIQUE (tenant_id, code)
);

-- Types par défaut pour les organisations existantes (les nouvelles les reçoivent au provisionnement).
INSERT INTO type_comite (id, tenant_id, code, libelle, niveau_rang, frequence_mois, documents_obligatoires, delai_cr_jours)
SELECT gen_random_uuid(), t.id, x.code, x.libelle, x.rang, x.freq, x.docs, x.delai
FROM tenant t
CROSS JOIN (VALUES
    ('PILOTAGE',  'Comité de pilotage', 1, 6, 'CONVOCATION,LISTE_PRESENCE,COMPTE_RENDU,RELEVE_DECISIONS', 15),
    ('PROJET',    'Comité projet',      2, 3, 'LISTE_PRESENCE,COMPTE_RENDU,RAPPORT_AVANCEMENT', 10),
    ('TECHNIQUE', 'Comité technique',   3, 1, 'LISTE_PRESENCE,COMPTE_RENDU', 7)
) AS x(code, libelle, rang, freq, docs, delai);

-- ---------- Comités ----------
CREATE TABLE comite (
    id                     UUID PRIMARY KEY,
    tenant_id              UUID NOT NULL REFERENCES tenant(id),
    noeud_id               UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    type_comite_id         UUID NOT NULL REFERENCES type_comite(id),
    libelle                VARCHAR(200) NOT NULL,
    frequence_mois         INT          NOT NULL,          -- copiée du type, modifiable par comité
    documents_obligatoires VARCHAR(500) NOT NULL,
    delai_cr_jours         INT          NOT NULL DEFAULT 15,
    president              VARCHAR(200),
    secretariat            VARCHAR(200),
    membres                TEXT,
    date_installation      DATE         NOT NULL,
    actif                  BOOLEAN      NOT NULL DEFAULT TRUE,
    cree_par               VARCHAR(120),
    cree_le                TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_comite_noeud ON comite (tenant_id, noeud_id);

-- ---------- Réunions ----------
CREATE TABLE reunion (
    id               UUID PRIMARY KEY,
    tenant_id        UUID NOT NULL REFERENCES tenant(id),
    comite_id        UUID NOT NULL REFERENCES comite(id) ON DELETE CASCADE,
    date_prevue      DATE NOT NULL,
    date_tenue       DATE,
    statut           VARCHAR(20) NOT NULL DEFAULT 'PLANIFIEE',  -- PLANIFIEE, TENUE, REPORTEE, ANNULEE
    lieu             VARCHAR(200),
    ordre_du_jour    TEXT,
    decisions        TEXT,
    nb_participants  INT,
    saisi_par        VARCHAR(120),
    cree_le          TIMESTAMPTZ NOT NULL DEFAULT now(),
    modifie_le       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_reunion_comite ON reunion (comite_id, date_prevue);

-- ---------- Livrables ----------
CREATE TABLE livrable (
    id                    UUID PRIMARY KEY,
    tenant_id             UUID NOT NULL REFERENCES tenant(id),
    noeud_id              UUID NOT NULL REFERENCES noeud(id) ON DELETE CASCADE,
    code                  VARCHAR(40),
    libelle               VARCHAR(300) NOT NULL,
    description           TEXT,
    type_livrable         VARCHAR(40),                      -- RAPPORT, ETUDE, OUVRAGE, LOGICIEL, FORMATION, AUTRE
    poids                 NUMERIC(7,4) NOT NULL,            -- en %, somme ≤ 100 par nœud
    echeance              DATE,
    conditionne_paiement  BOOLEAN NOT NULL DEFAULT TRUE,    -- sa validation débloque les paiements
    preuve_requise        BOOLEAN NOT NULL DEFAULT TRUE,
    statut                VARCHAR(20) NOT NULL DEFAULT 'PREVU',  -- PREVU, SOUMIS, VALIDE, REJETE
    soumis_par            UUID REFERENCES utilisateur(id),
    soumis_le             TIMESTAMPTZ,
    valide_par            UUID REFERENCES utilisateur(id),
    valide_le             TIMESTAMPTZ,
    motif                 TEXT,
    cree_par              VARCHAR(120),
    cree_le               TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_livrable_noeud ON livrable (tenant_id, noeud_id);
CREATE INDEX idx_livrable_statut ON livrable (tenant_id, statut);

-- ---------- Pièces : catégorie (compte rendu, liste de présence, PV de réception…) ----------
ALTER TABLE piece ADD COLUMN categorie VARCHAR(40);

-- ---------- Consolidation : indicateurs de gouvernance et de livrables ----------
ALTER TABLE consolidation
    ADD COLUMN reunions_attendues    INT NOT NULL DEFAULT 0,
    ADD COLUMN reunions_conformes    INT NOT NULL DEFAULT 0,
    ADD COLUMN taux_regularite       NUMERIC(9,4),
    ADD COLUMN taux_livrables        NUMERIC(9,4),
    ADD COLUMN nb_livrables          INT NOT NULL DEFAULT 0,
    ADD COLUMN nb_livrables_valides  INT NOT NULL DEFAULT 0,
    ADD COLUMN nb_livrables_retard   INT NOT NULL DEFAULT 0;
