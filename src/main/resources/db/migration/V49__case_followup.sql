-- Suivi après comité: the client's signed pieces collected by the DRI, and the
-- dates the DCM records (mise en place, clôture).
CREATE TABLE followup_piece (
    id             UUID PRIMARY KEY,
    credit_case_id UUID         NOT NULL REFERENCES credit_case (id),
    label          VARCHAR(200) NOT NULL,
    position       INTEGER      NOT NULL,
    file_name      VARCHAR(255),
    content_type   VARCHAR(255),
    size_bytes     BIGINT,
    storage_key    VARCHAR(512),
    received_at    TIMESTAMPTZ,
    received_by    UUID,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_followup_piece_case ON followup_piece (credit_case_id, position);

CREATE TABLE case_followup (
    id                 UUID PRIMARY KEY,
    credit_case_id     UUID        NOT NULL UNIQUE REFERENCES credit_case (id),
    mise_en_place_date DATE,
    mise_en_place_by   UUID,
    cloture_date       DATE,
    cloture_by         UUID,
    cloture_note       TEXT,
    updated_at         TIMESTAMPTZ NOT NULL
);
