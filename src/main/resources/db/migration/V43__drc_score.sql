-- The DRC's scoring of a dossier: one mark out of 5 per pillar of the fiche
-- d'analyse, weighted into a final score. Each scoring is a new version kept
-- with its author, time and observations, so the history stays traceable.

CREATE TABLE drc_score (
    id              UUID          PRIMARY KEY,
    credit_case_id  UUID          NOT NULL,
    version_number  INTEGER       NOT NULL,
    scored_by       UUID          NOT NULL,
    scored_at       TIMESTAMPTZ   NOT NULL,
    final_score     NUMERIC(3, 2) NOT NULL,
    observation     TEXT,
    CONSTRAINT uq_drc_score_version UNIQUE (credit_case_id, version_number)
);

CREATE INDEX ix_drc_score_credit_case_id ON drc_score (credit_case_id);

CREATE TABLE drc_score_line (
    score_id    UUID         NOT NULL REFERENCES drc_score (id) ON DELETE CASCADE,
    pilier      VARCHAR(32)  NOT NULL,
    weight_pct  INTEGER      NOT NULL,
    mark        INTEGER      NOT NULL CHECK (mark BETWEEN 1 AND 5),
    comment     TEXT,
    PRIMARY KEY (score_id, pilier)
);
