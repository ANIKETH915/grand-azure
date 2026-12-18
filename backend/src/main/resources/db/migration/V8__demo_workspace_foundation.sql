-- Demo metadata only. No public endpoint, credentials, or changes to private hotel tables.
-- The application must allocate slots transactionally and authorize every demo request.
CREATE SCHEMA grandazure_demo;
REVOKE ALL ON SCHEMA grandazure_demo FROM PUBLIC;

CREATE TABLE grandazure_demo.workspaces (
    workspace_id UUID PRIMARY KEY,
    role VARCHAR(5) NOT NULL CHECK (role IN ('ADMIN', 'STAFF')),
    -- HMAC of normalized client IP, computed by the future trusted backend.
    client_key BYTEA NOT NULL CHECK (octet_length(client_key) = 32),
    global_slot SMALLINT NOT NULL UNIQUE CHECK (global_slot BETWEEN 1 AND 20),
    client_slot SMALLINT NOT NULL CHECK (client_slot BETWEEN 1 AND 2),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT demo_fixed_lifetime CHECK (expires_at = created_at + INTERVAL '2 hours'),
    CONSTRAINT demo_client_slot UNIQUE (client_key, client_slot)
);
CREATE INDEX demo_workspace_expiry ON grandazure_demo.workspaces (expires_at);
REVOKE ALL ON TABLE grandazure_demo.workspaces FROM PUBLIC;

-- No update of workspace identity, role, slots or expiration is permitted.
CREATE FUNCTION grandazure_demo.reject_workspace_update() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
BEGIN
    RAISE EXCEPTION 'Demo workspace metadata is immutable';
END;
$$;
CREATE TRIGGER demo_workspace_immutable BEFORE UPDATE ON grandazure_demo.workspaces
FOR EACH ROW EXECUTE FUNCTION grandazure_demo.reject_workspace_update();
REVOKE ALL ON FUNCTION grandazure_demo.reject_workspace_update() FROM PUBLIC;

-- Allocate timestamps from the database clock, not from the client.
CREATE FUNCTION grandazure_demo.set_workspace_lifetime() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
BEGIN
    NEW.created_at := clock_timestamp();
    NEW.expires_at := NEW.created_at + INTERVAL '2 hours';
    RETURN NEW;
END;
$$;
CREATE TRIGGER demo_workspace_lifetime BEFORE INSERT ON grandazure_demo.workspaces
FOR EACH ROW EXECUTE FUNCTION grandazure_demo.set_workspace_lifetime();
REVOKE ALL ON FUNCTION grandazure_demo.set_workspace_lifetime() FROM PUBLIC;
