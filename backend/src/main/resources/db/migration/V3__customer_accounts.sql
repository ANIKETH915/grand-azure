-- Credentials are separate from existing guest records. Never auto-claim a guest by email.
CREATE TABLE customer_accounts (
    customer_id BIGINT PRIMARY KEY REFERENCES customers(customer_id) ON DELETE RESTRICT,
    password_hash VARCHAR(255) NOT NULL CHECK (btrim(password_hash) <> ''),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
