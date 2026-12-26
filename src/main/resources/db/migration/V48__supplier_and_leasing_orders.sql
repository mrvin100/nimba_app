-- Lot C: the supplier referential, the client's share capital and dirigeant's
-- title, the dossier's supplier and leasing contract number, and the bons de
-- commande / à livrer generated once the PV is final.
ALTER TABLE client ADD COLUMN capital_social VARCHAR(100);
ALTER TABLE client ADD COLUMN fonction_dirigeant VARCHAR(100);

CREATE TABLE supplier
(
    id                     UUID PRIMARY KEY,
    raison_sociale         VARCHAR(200) NOT NULL,
    forme_juridique        VARCHAR(100),
    capital_social         VARCHAR(100),
    siege_social           VARCHAR(300),
    rccm                   VARCHAR(100),
    representant_nom       VARCHAR(200),
    representant_fonction  VARCHAR(100),
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL
);

ALTER TABLE credit_case ADD COLUMN supplier_id UUID REFERENCES supplier (id);
ALTER TABLE credit_case ADD COLUMN numero_contrat_leasing VARCHAR(50);

CREATE TABLE leasing_order
(
    id                     UUID PRIMARY KEY,
    credit_case_id         UUID         NOT NULL REFERENCES credit_case (id),
    kind                   VARCHAR(20)  NOT NULL,
    materiel               TEXT         NOT NULL,
    date_livraison         DATE,
    prix_ttc               NUMERIC(19, 2),
    conditions_reglement   TEXT,
    document_date          DATE         NOT NULL,
    signataire1_nom        VARCHAR(150) NOT NULL,
    signataire1_titre      VARCHAR(150) NOT NULL,
    signataire1_civilite   VARCHAR(20),
    signataire2_nom        VARCHAR(150) NOT NULL,
    signataire2_titre      VARCHAR(150) NOT NULL,
    signataire2_civilite   VARCHAR(20),
    created_by             UUID         NOT NULL,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    UNIQUE (credit_case_id, kind)
);
