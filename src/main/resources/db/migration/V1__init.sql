CREATE TABLE plans (
    code                TEXT        PRIMARY KEY,
    name                TEXT        NOT NULL,
    max_friends         INTEGER     NOT NULL CHECK (max_friends >= 0),
    monthly_price_cents INTEGER     NOT NULL DEFAULT 0,
    is_active           BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE users (
    id            BIGSERIAL   PRIMARY KEY,
    email         TEXT        NOT NULL UNIQUE,
    password_hash TEXT        NOT NULL,
    plan_code     TEXT        NOT NULL REFERENCES plans(code),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- status: pending | accepted | rejected | cancelled | blocked
CREATE TABLE friendships (
    id            BIGSERIAL   PRIMARY KEY,
    requester_id  BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    addressee_id  BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status        TEXT        NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT friendships_distinct_users CHECK (requester_id <> addressee_id),
    CONSTRAINT friendships_unique_pair    UNIQUE (requester_id, addressee_id)
);

CREATE INDEX friendships_addressee_status_idx ON friendships (addressee_id, status);
CREATE INDEX friendships_requester_status_idx ON friendships (requester_id, status);

INSERT INTO plans (code, name, max_friends, monthly_price_cents) VALUES
    ('free',     'Free',     10,   0),
    ('standard', 'Standard', 100,  500),
    ('premium',  'Premium',  1000, 1500);
