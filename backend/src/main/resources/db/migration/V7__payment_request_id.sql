-- Additive migration for persistent payment request idempotency.
-- Preserves all historical payments and transaction_id records untouched.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS request_id UUID NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_request_id ON payments (request_id) WHERE request_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_payments_txn_lower ON payments (LOWER(btrim(transaction_id)));
