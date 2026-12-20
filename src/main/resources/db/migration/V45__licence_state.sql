-- The installation's licence: one row, created here so the trial of a new
-- installation (and of an existing one, on upgrade) starts when this migration
-- runs. It lives in the database so a backup carries it to a restored server.

CREATE TABLE licence_state (
    id               SMALLINT     PRIMARY KEY CHECK (id = 1),
    first_started_at TIMESTAMPTZ  NOT NULL,
    last_seen_at     TIMESTAMPTZ  NOT NULL,
    token            TEXT,
    installed_at     TIMESTAMPTZ,
    installed_by     UUID
);

INSERT INTO licence_state (id, first_started_at, last_seen_at) VALUES (1, now(), now());
