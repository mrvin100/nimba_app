-- Lot B: the leasing notification de financement, generated from the finalized PV.
-- The objet and the guarantee convention are entered once on the dossier and
-- reused by the fiche d'analyse, the notification and the FMP.
ALTER TABLE credit_case ADD COLUMN objet_financement TEXT;
ALTER TABLE credit_case ADD COLUMN convention_garanties VARCHAR(30);

-- An FMP generated before this change keeps its own objet; copy it onto the
-- dossier so the other documents read the same value.
UPDATE credit_case c
SET objet_financement = f.objet_financement
FROM fmp f
WHERE f.credit_case_id = c.id
  AND c.objet_financement IS NULL
  AND f.objet_financement IS NOT NULL;

CREATE TABLE financing_notice
(
    id                     UUID PRIMARY KEY,
    credit_case_id         UUID         NOT NULL UNIQUE REFERENCES credit_case (id),
    reference              VARCHAR(100),
    notice_date            DATE         NOT NULL,
    destinataire_fonction  VARCHAR(100) NOT NULL,
    destinataire_civilite  VARCHAR(20),
    objet_financement      TEXT,
    convention_garanties   VARCHAR(30),
    signataire1_nom        VARCHAR(150) NOT NULL,
    signataire1_titre      VARCHAR(150) NOT NULL,
    signataire1_civilite   VARCHAR(20),
    signataire2_nom        VARCHAR(150) NOT NULL,
    signataire2_titre      VARCHAR(150) NOT NULL,
    signataire2_civilite   VARCHAR(20),
    created_by             UUID         NOT NULL,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL
);
