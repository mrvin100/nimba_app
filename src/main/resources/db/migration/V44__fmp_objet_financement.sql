-- What the financing is for, printed at the end of the committee's decision on
-- the FMP (« … sur une durée de 24 mois pour l’acquisition de 02 camions
-- citernes … »). Optional: an FMP generated before this column prints the
-- decision without it.
ALTER TABLE fmp ADD COLUMN objet_financement VARCHAR(500);
