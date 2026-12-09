-- Spécification MS GAR v0.2 (02/12/2026) : alignement du module Cadre de performance.

-- Circuits CIR-01 à CIR-05 : le CPROG est le validateur final ; les étapes intermédiaires de l'ancien circuit
-- (validation sectorielle, contrôle, arbitrage) disparaissent. Les saisies qui y étaient attendent le validateur final.
UPDATE objectif_perf    SET etat = 'SOUMIS' WHERE etat = 'VALIDE_SECTORIEL';
UPDATE resultat_attendu SET etat = 'SOUMIS' WHERE etat = 'VALIDE_SECTORIEL';
UPDATE indicateur       SET etat = 'SOUMIS' WHERE etat = 'VALIDE_SECTORIEL';
UPDATE etat_saisie_perf SET etat = 'SOUMIS' WHERE etat IN ('CONTROLE', 'ARBITRE');

-- Le gel du référentiel suit désormais les phases de la campagne (B.4.2) : plus de verrou posé par la DPB.
DROP TABLE verrou_referentiel;

-- Objectif général rattaché à un axe du PND lu du MS Cadrage (C.1.3, PO-GAR-04).
ALTER TABLE objectif_perf ADD COLUMN axe_pnd VARCHAR(40);

-- Phase « Actualisation du référentiel » (avril – juin) : le cadre stratégique (DPBEP) relève du MS Cadrage (B.8.1).
UPDATE campagne_cmr SET phase = 'ACTUALISATION_REFERENTIEL' WHERE phase = 'CADRE_STRATEGIQUE';
ALTER TABLE campagne_cmr ALTER COLUMN phase SET DEFAULT 'ACTUALISATION_REFERENTIEL';

-- CG-PERF-06 : le RPROG déclenche le passage au trimestre suivant pour son programme.
ALTER TABLE version_suivi ADD COLUMN programme_id UUID REFERENCES noeud(id) ON DELETE CASCADE;
ALTER TABLE version_suivi ADD COLUMN ouverte_par UUID REFERENCES utilisateur(id);
ALTER TABLE version_suivi DROP CONSTRAINT version_suivi_tenant_id_exercice_numero_key;
INSERT INTO version_suivi (id, tenant_id, exercice, numero, statut, ouverte_le, cloturee_le, programme_id)
SELECT gen_random_uuid(), v.tenant_id, v.exercice, v.numero, v.statut, v.ouverte_le, v.cloturee_le, n.id
FROM version_suivi v JOIN noeud n ON n.tenant_id = v.tenant_id AND n.parent_id IS NULL
WHERE v.programme_id IS NULL;
DELETE FROM version_suivi WHERE programme_id IS NULL;
ALTER TABLE version_suivi ALTER COLUMN programme_id SET NOT NULL;
CREATE UNIQUE INDEX ux_version_suivi ON version_suivi (tenant_id, programme_id, exercice, numero);
