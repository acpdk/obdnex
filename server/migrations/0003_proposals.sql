CREATE TABLE proposals (
    kind text NOT NULL CHECK (kind IN ('component', 'code')),
    subject text NOT NULL,
    content jsonb NOT NULL,
    state text NOT NULL DEFAULT 'pending' CHECK (state IN ('pending', 'approved', 'rejected')),
    source text NOT NULL,
    created timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (kind, subject)
);
