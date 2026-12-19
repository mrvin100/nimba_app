-- The client's bank accounts, captured once on the client record and then
-- picked on each credit case and caution dossier (instead of retyping the
-- number every time). The case and the dossier keep their own copy of the
-- number they were opened against, so a document stays as it was printed.

CREATE TABLE client_account (
    id          UUID         PRIMARY KEY,
    client_id   UUID         NOT NULL REFERENCES client (id) ON DELETE CASCADE,
    numero      VARCHAR(50)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_client_account_numero UNIQUE (client_id, numero)
);

CREATE INDEX ix_client_account_client_id ON client_account (client_id);

-- Every account number already used on a credit case or a caution dossier
-- becomes one of its client's accounts.
INSERT INTO client_account (id, client_id, numero, created_at)
SELECT gen_random_uuid(), used.client_id, used.numero, now()
FROM (
    SELECT client_id, btrim(account_number) AS numero
    FROM credit_case
    WHERE client_id IS NOT NULL AND account_number IS NOT NULL AND btrim(account_number) <> ''
    UNION
    SELECT client_id, btrim(content_json::jsonb ->> 'numeroCompte') AS numero
    FROM caution_dossier
    WHERE content_json::jsonb ->> 'numeroCompte' IS NOT NULL AND btrim(content_json::jsonb ->> 'numeroCompte') <> ''
) used
WHERE EXISTS (SELECT 1 FROM client c WHERE c.id = used.client_id)
ON CONFLICT (client_id, numero) DO NOTHING;
