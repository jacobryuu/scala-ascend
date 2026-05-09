-- Case-insensitive email + DB-driven default plan flag.
CREATE EXTENSION IF NOT EXISTS citext;

-- Migrate users.email to citext for case-insensitive uniqueness/comparison.
ALTER TABLE users ALTER COLUMN email TYPE CITEXT USING email::citext;

-- Default plan flag: exactly one row should be true.
ALTER TABLE plans ADD COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE plans SET is_default = TRUE WHERE code = 'free';

CREATE UNIQUE INDEX plans_only_one_default
    ON plans ((is_default))
    WHERE is_default = TRUE;
