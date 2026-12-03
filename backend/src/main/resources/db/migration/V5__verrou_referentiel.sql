-- PO-PERF-01/02 : la DGB / DPB verrouille le référentiel d'un exercice après validation centrale,
-- pour empêcher toute création ou modification d'indicateurs en cours d'exercice.
CREATE TABLE verrou_referentiel (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenant(id),
    exercice     INT NOT NULL,
    verrouille   BOOLEAN NOT NULL DEFAULT FALSE,
    modifie_par  UUID REFERENCES utilisateur(id),
    modifie_le   TIMESTAMPTZ NOT NULL DEFAULT now(),
    motif        VARCHAR(500),
    UNIQUE (tenant_id, exercice)
);
