-- Independent hotels in one database. Every registered hotel gets its own set of the hotel tables in its own
-- schema (ga_h_<hotel id>), the same separation demo workspaces already use. The hotel that existed before
-- this migration stays exactly where it is, in "public". Nothing recorded earlier is moved or changed.
CREATE SCHEMA grandazure_hotels;
REVOKE ALL ON SCHEMA grandazure_hotels FROM PUBLIC;

CREATE TABLE grandazure_hotels.hotels (
    hotel_id UUID PRIMARY KEY,
    -- Staff type this when they sign in. It is a name, not a secret.
    hotel_code VARCHAR(12) NOT NULL UNIQUE CHECK (hotel_code ~ '^[A-Z0-9]{4,12}$'),
    schema_name VARCHAR(40) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT hotel_schema CHECK (schema_name IN ('public', 'ga_h_' || replace(hotel_id::text, '-', '')))
);
INSERT INTO grandazure_hotels.hotels(hotel_id, hotel_code, schema_name)
    VALUES ('00000000-0000-4000-8000-000000000001', 'GRANDAZURE', 'public');

-- Registered administrators sign in with their email address, so it is unique across all hotels.
CREATE TABLE grandazure_hotels.admin_logins (
    email VARCHAR(254) PRIMARY KEY CHECK (email = lower(btrim(email)) AND email <> ''),
    hotel_id UUID NOT NULL REFERENCES grandazure_hotels.hotels(hotel_id) ON DELETE RESTRICT,
    staff_id BIGINT NOT NULL,
    UNIQUE (hotel_id, staff_id)
);

-- Counts recent registrations per visitor. client_key is an HMAC of the address, never the address itself.
CREATE TABLE grandazure_hotels.registration_events (
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    client_key BYTEA NOT NULL CHECK (octet_length(client_key) = 32)
);
REVOKE ALL ON ALL TABLES IN SCHEMA grandazure_hotels FROM PUBLIC;

-- Every schema that holds hotel tables. A later migration that changes those tables must loop over this list.
CREATE FUNCTION grandazure_hotels.schemas() RETURNS SETOF text
LANGUAGE sql STABLE SET search_path = pg_catalog AS $$
    SELECT schema_name::text FROM grandazure_hotels.hotels
    UNION ALL
    SELECT 'ga_dw_' || replace(workspace_id::text, '-', '') FROM grandazure_demo.provisioned
$$;
REVOKE ALL ON FUNCTION grandazure_hotels.schemas() FROM PUBLIC;

-- Which department someone works in. For information only; it gives no rights.
DO $$
DECLARE s text;
BEGIN
    FOR s IN SELECT grandazure_hotels.schemas() LOOP
        IF to_regclass(format('%I.staff_accounts', s)) IS NOT NULL THEN
            EXECUTE format('ALTER TABLE %I.staff_accounts ADD COLUMN department VARCHAR(60)', s);
        END IF;
    END LOOP;
END $$;

-- An empty set of hotel tables. Used for registered hotels and for demo workspaces.
CREATE FUNCTION grandazure_hotels.create_tables(s text) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE t text;
BEGIN
    IF s IS NULL OR s !~ '^ga_(h|dw)_[0-9a-f]{32}$' THEN RAISE EXCEPTION 'Invalid hotel schema name'; END IF;
    -- Fails if the schema exists: one is never reused.
    EXECUTE format('CREATE SCHEMA %I', s);
    EXECUTE format('REVOKE ALL ON SCHEMA %I FROM PUBLIC', s);
    FOREACH t IN ARRAY ARRAY['app_settings', 'staff_accounts', 'staff_audit', 'customers', 'customer_accounts', 'rooms',
        'bookings', 'payments', 'ga_folios', 'ga_charges', 'ga_refunds', 'ga_invoices', 'ga_service_catalog',
        'ga_inventory', 'ga_stock_movements', 'ga_tasks', 'ga_pricing_rules', 'ga_closings'] LOOP
        -- Copies columns, identities, checks, unique and exclusion rules and indexes, but no rows.
        EXECUTE format('CREATE TABLE %I.%I (LIKE public.%I INCLUDING ALL)', s, t, t);
    END LOOP;
    EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA %I FROM PUBLIC', s);
    EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA %I FROM PUBLIC', s);
    -- LIKE leaves foreign keys out. These point inside the same schema only.
    EXECUTE format('ALTER TABLE %1$I.bookings ADD FOREIGN KEY(customer_id) REFERENCES %1$I.customers(customer_id) ON DELETE RESTRICT, ADD FOREIGN KEY(room_id) REFERENCES %1$I.rooms(room_id) ON DELETE RESTRICT', s);
    EXECUTE format('ALTER TABLE %1$I.payments ADD FOREIGN KEY(booking_id) REFERENCES %1$I.bookings(booking_id) ON DELETE RESTRICT', s);
    EXECUTE format('ALTER TABLE %1$I.customer_accounts ADD FOREIGN KEY(customer_id) REFERENCES %1$I.customers(customer_id) ON DELETE RESTRICT', s);
    EXECUTE format('ALTER TABLE %1$I.ga_folios ADD FOREIGN KEY(booking_id) REFERENCES %1$I.bookings(booking_id)', s);
    EXECUTE format('ALTER TABLE %1$I.ga_charges ADD FOREIGN KEY(booking_id) REFERENCES %1$I.ga_folios(booking_id), ADD FOREIGN KEY(service_id) REFERENCES %1$I.ga_service_catalog(id)', s);
    EXECUTE format('ALTER TABLE %1$I.ga_refunds ADD FOREIGN KEY(payment_id) REFERENCES %1$I.payments(payment_id)', s);
    EXECUTE format('ALTER TABLE %1$I.ga_invoices ADD FOREIGN KEY(booking_id) REFERENCES %1$I.ga_folios(booking_id)', s);
    EXECUTE format('ALTER TABLE %1$I.ga_stock_movements ADD FOREIGN KEY(item_id) REFERENCES %1$I.ga_inventory(id)', s);
    EXECUTE format('ALTER TABLE %1$I.ga_tasks ADD FOREIGN KEY(room_id) REFERENCES %1$I.rooms(room_id)', s);
END;
$$;
REVOKE ALL ON FUNCTION grandazure_hotels.create_tables(text) FROM PUBLIC;

-- Same result as before (V10); the tables now come from the shared function above.
CREATE OR REPLACE FUNCTION grandazure_demo.provision_workspace(p_id uuid) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE
    s text := 'ga_dw_' || replace(p_id::text, '-', '');
    w_role text;
    table_name text;
    row_limit integer;
    actor bigint;
BEGIN
    SELECT role INTO STRICT w_role FROM grandazure_demo.workspaces
        WHERE workspace_id = p_id AND expires_at > clock_timestamp() FOR UPDATE;
    PERFORM grandazure_hotels.create_tables(s);
    FOR table_name, row_limit IN SELECT * FROM (VALUES
        ('app_settings',100), ('staff_accounts',20), ('staff_audit',1000),
        ('customers',150), ('customer_accounts',150), ('rooms',60),
        ('bookings',100), ('payments',300), ('ga_folios',150),
        ('ga_charges',500), ('ga_refunds',300), ('ga_invoices',150),
        ('ga_service_catalog',100), ('ga_inventory',100), ('ga_stock_movements',500),
        ('ga_tasks',300), ('ga_pricing_rules',100), ('ga_closings',100)
    ) AS limits(relname, maximum_rows)
    LOOP
        EXECUTE format('CREATE TRIGGER demo_row_limit BEFORE INSERT ON %I.%I FOR EACH ROW EXECUTE FUNCTION grandazure_demo.limit_rows(%L)', s, table_name, row_limit);
    END LOOP;
    EXECUTE format('INSERT INTO %I.staff_accounts(username,full_name,password_hash,role) VALUES ($1,$2,$3,$4) RETURNING staff_id', s)
        INTO actor USING 'demo-actor', CASE WHEN w_role = 'ADMIN' THEN 'Demo Administrator' ELSE 'Demo Staff' END, '!DEMO_LOGIN_DISABLED!', w_role;
    IF actor <> 1 THEN RAISE EXCEPTION 'Unexpected demo actor identity'; END IF;
    PERFORM grandazure_demo.seed_workspace_data(s);
    INSERT INTO grandazure_demo.provisioned(workspace_id) VALUES (p_id);
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.provision_workspace(uuid) FROM PUBLIC;
