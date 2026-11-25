CREATE TABLE reports (
    id uuid PRIMARY KEY,
    kind text NOT NULL CHECK (kind IN ('scan', 'test', 'case')),
    schema_version integer NOT NULL,
    month date NOT NULL DEFAULT date_trunc('month', now())::date,
    make text,
    model text,
    year smallint,
    fuel text,
    displacement real,
    body jsonb NOT NULL
);

CREATE INDEX ON reports (month);

CREATE TABLE knowledge (
    version bigserial PRIMARY KEY,
    state text NOT NULL DEFAULT 'candidate' CHECK (state IN ('candidate', 'published', 'rejected')),
    metrics jsonb NOT NULL DEFAULT '{}',
    bundle bytea NOT NULL,
    created timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ON knowledge (version DESC) WHERE state = 'published';
