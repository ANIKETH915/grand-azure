-- Convert existing employees to the two approved access levels; never remove accounts.
ALTER TABLE staff_accounts DROP CONSTRAINT staff_accounts_role_check;
UPDATE staff_accounts SET role='STAFF' WHERE role IN ('RECEPTIONIST','HOUSEKEEPING','ACCOUNTANT');
ALTER TABLE staff_accounts ADD CONSTRAINT staff_accounts_role_check CHECK (role IN ('ADMIN','STAFF'));
ALTER TABLE staff_accounts ADD COLUMN email VARCHAR(254), ADD COLUMN phone VARCHAR(32),
 ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
 ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0 CHECK (session_version >= 0);
ALTER TABLE customers ADD COLUMN address VARCHAR(500);
CREATE TABLE staff_audit (
 audit_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 actor_id BIGINT NOT NULL,
 action VARCHAR(40) NOT NULL,
 target_kind VARCHAR(16) NOT NULL,
 target_id BIGINT NOT NULL,
 occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_staff_audit_time ON staff_audit (audit_id DESC);
-- No historical events are fabricated; audit starts when this migration is applied.
