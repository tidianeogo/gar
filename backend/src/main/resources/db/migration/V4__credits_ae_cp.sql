-- Double comptabilité budgétaire (directives UEMOA) : chaque ligne budgétaire porte des autorisations
-- d'engagement (AE) et des crédits de paiement (CP). Les colonnes historiques montant_initial / montant_revise
-- sont les CP (le TCB et l'IEB restent calculés sur les CP) ; les AE sont ajoutées, initialisées aux CP.
ALTER TABLE ligne_budget ADD COLUMN ae_initial NUMERIC(20,2);
ALTER TABLE ligne_budget ADD COLUMN ae_revise  NUMERIC(20,2);
UPDATE ligne_budget SET ae_initial = montant_initial, ae_revise = montant_revise;
ALTER TABLE ligne_budget ALTER COLUMN ae_initial SET NOT NULL;
ALTER TABLE ligne_budget ALTER COLUMN ae_revise  SET NOT NULL;
COMMENT ON COLUMN ligne_budget.montant_initial IS 'CP initiaux (LFI)';
COMMENT ON COLUMN ligne_budget.montant_revise  IS 'CP ouverts (révisés)';
COMMENT ON COLUMN ligne_budget.ae_initial      IS 'AE initiales (LFI)';
COMMENT ON COLUMN ligne_budget.ae_revise       IS 'AE ouvertes (révisées)';
