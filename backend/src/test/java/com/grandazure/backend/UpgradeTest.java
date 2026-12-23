package com.grandazure.backend;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** A hotel that already has records, and an open demo workspace, moves to the actual-stay columns untouched. */
class UpgradeTest extends HotelTest {
    @Test
    void existingRecordsSurviveTheUpgrade() {
        String name = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        db.execute("CREATE DATABASE " + name);
        var source = new DriverManagerDataSource(jdbcUrl(name), DB.getUsername(), DB.getPassword());
        var old = new JdbcTemplate(source);
        flyway(source, "11").migrate();
        String workspace = "7d9f1c1e-0000-4000-8000-000000000001", schema = "ga_dw_" + workspace.replace("-", "");
        old.execute("CREATE SCHEMA " + schema);
        for (String table : new String[] {"bookings", "payments", "ga_refunds", "ga_invoices"}) old.execute("CREATE TABLE " + schema + "." + table + " (LIKE public." + table + " INCLUDING ALL)");
        // Only the list of open workspaces matters here, not how one is made.
        old.execute("SET session_replication_role=replica; INSERT INTO grandazure_demo.provisioned VALUES ('" + workspace + "'); SET session_replication_role=DEFAULT");
        old.execute("INSERT INTO customers(full_name,email) VALUES ('Earlier Guest','earlier@example.test'); INSERT INTO rooms(room_number,room_type,floor,price,capacity) VALUES ('1','DELUXE',1,1000,2);"
                + "INSERT INTO bookings(customer_id,room_id,check_in,check_out,guest_count,nightly_rate,total_amount,booking_status) SELECT customer_id,room_id,DATE '2026-01-01',DATE '2026-01-03',1,1000,2000,'CHECKED_OUT' FROM customers,rooms");
        old.execute("INSERT INTO " + schema + ".bookings SELECT * FROM public.bookings");
        String before = old.queryForObject("SELECT row_to_json(b)::text FROM (SELECT booking_id,check_in,check_out,total_amount,booking_status FROM bookings) b", String.class);

        flyway(source, "latest").migrate();

        assertEquals(before, old.queryForObject("SELECT row_to_json(b)::text FROM (SELECT booking_id,check_in,check_out,total_amount,booking_status FROM bookings) b", String.class));
        for (String s : new String[] {"public", schema}) {
            assertEquals("2026-01-03", old.queryForObject("SELECT room_held_until::text FROM " + s + ".bookings WHERE actual_check_in IS NULL", String.class));
            assertEquals(1, old.queryForObject("SELECT count(*) FROM pg_constraint WHERE contype='x' AND conrelid='" + s + ".bookings'::regclass", Integer.class));
            old.queryForList("SELECT p.business_date,r.business_date,i.business_date FROM " + s + ".payments p," + s + ".ga_refunds r," + s + ".ga_invoices i");
        }
    }

    @Test
    void anExistingHotelKeepsItsAccountsWhenOthersCanRegister() {
        String name = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        db.execute("CREATE DATABASE " + name);
        var source = new DriverManagerDataSource(jdbcUrl(name), DB.getUsername(), DB.getPassword());
        var old = new JdbcTemplate(source);
        flyway(source, "12").migrate();
        old.execute("INSERT INTO staff_accounts(username,full_name,password_hash,role,session_version) VALUES ('owner','First Owner','hash-1','ADMIN',4),('desk','Desk','hash-2','STAFF',2);"
                + "INSERT INTO customers(full_name,email) VALUES ('Earlier Guest','earlier@example.test'); INSERT INTO rooms(room_number,room_type,floor,price,capacity) VALUES ('1','DELUXE',1,1000,2);"
                + "INSERT INTO bookings(customer_id,room_id,check_in,check_out,guest_count,nightly_rate,total_amount) SELECT customer_id,room_id,DATE '2026-01-01',DATE '2026-01-03',1,1000,2000 FROM customers,rooms;"
                + "INSERT INTO ga_folios(booking_id,room_tax_pct) SELECT booking_id,12 FROM bookings; INSERT INTO payments(booking_id,payment_method,amount,transaction_id) SELECT booking_id,'CASH',500,'T-1' FROM bookings;"
                + "INSERT INTO ga_invoices(booking_id,snapshot,total,actor_id) SELECT booking_id,'Invoice text',2240,1 FROM bookings");
        String workspace = UUID.randomUUID().toString();
        old.update("INSERT INTO grandazure_demo.workspaces(workspace_id,role,client_key,global_slot,client_slot) VALUES (?::uuid,'ADMIN',?,1,1)", workspace, new byte[32]);
        old.query("SELECT grandazure_demo.provision_workspace(?::uuid)", r -> {}, workspace);
        String all = "SELECT concat_ws('|',(SELECT json_agg(x ORDER BY staff_id) FROM (SELECT staff_id,username,full_name,password_hash,role,active,session_version FROM staff_accounts) x),(SELECT json_agg(b) FROM bookings b),"
                + "(SELECT json_agg(p) FROM payments p),(SELECT json_agg(i) FROM ga_invoices i),(SELECT json_agg(s ORDER BY setting_key) FROM app_settings s))";
        String before = old.queryForObject(all, String.class);

        flyway(source, "latest").migrate();

        assertEquals(before, old.queryForObject(all, String.class));
        assertEquals("public", old.queryForObject("SELECT schema_name FROM grandazure_hotels.hotels", String.class));
        old.queryForList("SELECT department FROM ga_dw_" + workspace.replace("-", "") + ".staff_accounts");
        old.query("SELECT grandazure_demo.release_workspace(?::uuid)", r -> {}, workspace);
        assertEquals(0, flyway(source, "latest").migrate().migrationsExecuted);
    }

    private static Flyway flyway(javax.sql.DataSource source, String target) {
        return Flyway.configure().dataSource(source).locations("classpath:db/migration").target(target).load();
    }
}
