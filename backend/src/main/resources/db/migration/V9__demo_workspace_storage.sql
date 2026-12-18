-- Only demo metadata and newly allocated empty schemas. No private rows are copied.
CREATE TABLE grandazure_demo.provisioned (
    workspace_id UUID PRIMARY KEY REFERENCES grandazure_demo.workspaces(workspace_id) ON DELETE RESTRICT
);
CREATE TABLE grandazure_demo.creation_events (
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    client_key BYTEA NOT NULL CHECK (octet_length(client_key)=32)
);
CREATE INDEX demo_creation_time ON grandazure_demo.creation_events(created_at);
REVOKE ALL ON TABLE grandazure_demo.provisioned, grandazure_demo.creation_events FROM PUBLIC;

-- Keep demo storage bounded. All application operations in a workspace must
-- take the workspace row lock before touching its tables.
CREATE FUNCTION grandazure_demo.limit_rows() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE n bigint;
BEGIN
    EXECUTE format('SELECT count(*) FROM %I.%I', TG_TABLE_SCHEMA, TG_TABLE_NAME) INTO n;
    IF n >= TG_ARGV[0]::integer THEN
        RAISE EXCEPTION USING ERRCODE='23514', MESSAGE='Demo workspace record limit reached';
    END IF;
    RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.limit_rows() FROM PUBLIC;

CREATE FUNCTION grandazure_demo.provision_workspace(p_id uuid) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE
    s text := 'ga_dw_' || replace(p_id::text,'-','');
    w_role text;
    table_name text;
    row_limit integer;
    actor bigint;
BEGIN
    SELECT role INTO STRICT w_role FROM grandazure_demo.workspaces
        WHERE workspace_id=p_id AND expires_at>clock_timestamp() FOR UPDATE;
    -- Never reuse an existing schema, even if it has the expected name.
    EXECUTE format('CREATE SCHEMA %I',s);
    EXECUTE format('REVOKE ALL ON SCHEMA %I FROM PUBLIC',s);
    FOR table_name, row_limit IN SELECT * FROM (VALUES
        ('app_settings',100), ('staff_accounts',20), ('staff_audit',1000),
        ('customers',150), ('customer_accounts',150), ('rooms',60),
        ('bookings',150), ('payments',300), ('ga_folios',150),
        ('ga_charges',500), ('ga_refunds',300), ('ga_invoices',150),
        ('ga_service_catalog',100), ('ga_inventory',100), ('ga_stock_movements',500),
        ('ga_tasks',300), ('ga_pricing_rules',100), ('ga_closings',100)
    ) AS limits(relname, maximum_rows)
    LOOP
        -- INCLUDING ALL preserves identity, CHECK, UNIQUE, exclusion and partial indexes.
        -- No data is copied. V1-V7 declare no sequence-backed serial defaults.
        EXECUTE format('CREATE TABLE %I.%I (LIKE public.%I INCLUDING ALL)',s,table_name,table_name);
        EXECUTE format('REVOKE ALL ON TABLE %I.%I FROM PUBLIC',s,table_name);
        EXECUTE format('CREATE TRIGGER demo_row_limit BEFORE INSERT ON %I.%I FOR EACH ROW EXECUTE FUNCTION grandazure_demo.limit_rows(%L)',s,table_name,row_limit);
    END LOOP;
    EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA %I FROM PUBLIC',s);
    -- LIKE intentionally does not copy foreign keys. Re-create them locally, never referencing public rows.
    EXECUTE format('ALTER TABLE %I.bookings ADD FOREIGN KEY(customer_id) REFERENCES %I.customers(customer_id) ON DELETE RESTRICT, ADD FOREIGN KEY(room_id) REFERENCES %I.rooms(room_id) ON DELETE RESTRICT',s,s,s);
    EXECUTE format('ALTER TABLE %I.payments ADD FOREIGN KEY(booking_id) REFERENCES %I.bookings(booking_id) ON DELETE RESTRICT',s,s);
    EXECUTE format('ALTER TABLE %I.customer_accounts ADD FOREIGN KEY(customer_id) REFERENCES %I.customers(customer_id) ON DELETE RESTRICT',s,s);
    EXECUTE format('ALTER TABLE %I.ga_folios ADD FOREIGN KEY(booking_id) REFERENCES %I.bookings(booking_id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_charges ADD FOREIGN KEY(booking_id) REFERENCES %I.ga_folios(booking_id), ADD FOREIGN KEY(service_id) REFERENCES %I.ga_service_catalog(id)',s,s,s);
    EXECUTE format('ALTER TABLE %I.ga_refunds ADD FOREIGN KEY(payment_id) REFERENCES %I.payments(payment_id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_invoices ADD FOREIGN KEY(booking_id) REFERENCES %I.ga_folios(booking_id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_stock_movements ADD FOREIGN KEY(item_id) REFERENCES %I.ga_inventory(id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_tasks ADD FOREIGN KEY(room_id) REFERENCES %I.rooms(room_id)',s,s);
    EXECUTE format('INSERT INTO %I.staff_accounts(username,full_name,password_hash,role) VALUES ($1,$2,$3,$4) RETURNING staff_id',s)
        INTO actor USING 'demo-actor', CASE WHEN w_role='ADMIN' THEN 'Demo Administrator' ELSE 'Demo Staff' END, '!DEMO_LOGIN_DISABLED!', w_role;
    IF actor<>1 THEN RAISE EXCEPTION 'Unexpected demo actor identity'; END IF;
    EXECUTE format('INSERT INTO %I.app_settings(setting_key,setting_value) VALUES (''hotel_name'',''Grand Azure Demo''),(''currency'',''INR'')',s);
    INSERT INTO grandazure_demo.provisioned(workspace_id) VALUES(p_id);
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.provision_workspace(uuid) FROM PUBLIC;

-- This function can only release a tracked workspace. No CASCADE: unexpected
-- external dependencies or objects make the operation fail closed and roll back.
CREATE FUNCTION grandazure_demo.release_workspace(p_id uuid) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE s text := 'ga_dw_' || replace(p_id::text,'-','');
BEGIN
    PERFORM 1 FROM grandazure_demo.workspaces WHERE workspace_id=p_id FOR UPDATE;
    IF NOT FOUND THEN RETURN; END IF;
    IF EXISTS(SELECT 1 FROM grandazure_demo.provisioned WHERE workspace_id=p_id) THEN
        EXECUTE format('DROP TABLE %1$I.app_settings, %1$I.staff_accounts, %1$I.staff_audit, %1$I.customers, %1$I.customer_accounts, %1$I.rooms, %1$I.bookings, %1$I.payments, %1$I.ga_folios, %1$I.ga_charges, %1$I.ga_refunds, %1$I.ga_invoices, %1$I.ga_service_catalog, %1$I.ga_inventory, %1$I.ga_stock_movements, %1$I.ga_tasks, %1$I.ga_pricing_rules, %1$I.ga_closings RESTRICT',s);
        EXECUTE format('DROP SCHEMA %I RESTRICT',s);
        DELETE FROM grandazure_demo.provisioned WHERE workspace_id=p_id;
    ELSIF to_regnamespace(s) IS NOT NULL THEN
        RAISE EXCEPTION 'Untracked demo schema; automatic cleanup refused';
    END IF;
    DELETE FROM grandazure_demo.workspaces WHERE workspace_id=p_id;
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.release_workspace(uuid) FROM PUBLIC;
