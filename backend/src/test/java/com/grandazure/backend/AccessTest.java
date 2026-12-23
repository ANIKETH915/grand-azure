package com.grandazure.backend;

import static org.junit.jupiter.api.Assertions.*;

import com.grandazure.backend.security.AuthConfiguration;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

/** Who may come in, for how long, and what they may touch. */
class AccessTest extends HotelTest {
    @Autowired JwtEncoder encoder;
    @Autowired JwtDecoder decoder;

    private String issued(String who, Instant from, Instant until) {
        long id = db.queryForObject("SELECT staff_id FROM staff_accounts WHERE username=?", Long.class, who);
        // The account version comes from a real sign-in, so only the times differ.
        Object version = decoder.decode(token(who)).getClaim("sv");
        var claims = JwtClaimsSet.builder().issuer(AuthConfiguration.ISSUER).audience(List.of(AuthConfiguration.AUDIENCE)).subject("staff:" + id).claim("sv", version).issuedAt(from).expiresAt(until).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @Test
    void signInNeedsTheRightPassword() {
        login("staff", "not the password").expect(401);
        login("nobody", password()).expect(401);
        login("staff", password()).expect(200);
        assertEquals("STAFF", get("staff", "/auth/me").expect(200).text("role"));
    }

    @Test
    void sessionsEndAndCannotBeForged() {
        Instant now = Instant.now();
        send("GET", "/api/v1/auth/me", null, issued("staff", now.minusSeconds(5), now.plusSeconds(60))).expect(200);
        send("GET", "/api/v1/auth/me", null, issued("staff", now.minusSeconds(900), now.minusSeconds(1))).expect(401);
        send("GET", "/api/v1/auth/me", null, issued("staff", now, now.plusSeconds(3600))).expect(401);
        String good = token("staff");
        String[] parts = good.split("\\.");
        send("GET", "/api/v1/auth/me", null, parts[0] + "." + token("admin").split("\\.")[1] + "." + parts[2]).expect(401);
        send("GET", "/api/v1/bookings", null, null).expect(401);
    }

    @Test
    void aSwitchedOffAccountLosesItsOpenSession() {
        String name = "off" + UUID.randomUUID().toString().substring(0, 8);
        long id = db.queryForObject("INSERT INTO staff_accounts(username,password_hash,full_name,role) VALUES (?,?,'Leaving','STAFF') RETURNING staff_id", Long.class, name, passwords.encode(password()));
        String open = login(name, password()).expect(200).text("accessToken");
        send("PUT", "/api/v1/staff/" + id + "/active", Map.of("active", false), token("admin")).expect(200);
        int after = send("GET", "/api/v1/bookings", null, open).status();
        assertTrue(after == 401 || after == 403, "The old session still works: " + after);
        login(name, password()).expect(401);
    }

    @Test
    void staffCannotUseAdministratorPowers() {
        for (String path : List.of("/staff", "/operations/analytics?from=2026-01-01&to=2026-01-02", "/operations/closing", "/operations/audit", "/operations/settings", "/operations/pricing"))
            get("staff", path).expect(403);
        for (String action : List.of("discount", "refund", "close-day", "settings-save", "rule-save", "price-apply", "service-save", "inventory-save", "room-hold"))
            operation("staff", action).expect(403);
        post("staff", "/rooms", Map.of()).expect(403);
        get("admin", "/staff").expect(200);
    }

    @Test
    void onlyTheHotelsOwnWebsiteMayCallFromABrowser() {
        var ours = send("OPTIONS", "/api/v1/bookings", null, null, "Origin", ORIGIN, "Access-Control-Request-Method", "GET").expect(200);
        assertEquals(ORIGIN, ours.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        var other = send("OPTIONS", "/api/v1/bookings", null, null, "Origin", "https://elsewhere.test", "Access-Control-Request-Method", "GET").expect(403);
        assertTrue(other.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
        assertEquals("nosniff", get("staff", "/auth/me").headers().firstValue("X-Content-Type-Options").orElse(null));
    }

    @Test
    void hostileTextIsOnlyText() {
        long room = room();
        reserve(room, today(), today().plusDays(1)).expect(201);
        String attack = "%27%3B%20DROP%20TABLE%20bookings%3B--";
        assertEquals(0, get("staff", "/bookings?q=" + attack).expect(200).body().size());
        assertEquals(1, get("staff", "/bookings").expect(200).body().size());
        var wrong = send("POST", "/api/v1/bookings", "{not json", token("staff")).expect(400);
        assertFalse(wrong.body().toString().contains("Exception"));
    }

    @Test
    void demoVisitorsStayInTheirOwnWorkspace() {
        String one = demo("ADMIN"), two = demo("STAFF");
        int before = send("GET", "/api/v1/demo/rooms", null, two).expect(200).body().size();
        var room = Map.of("roomNumber", "ISO1", "roomType", "DELUXE", "floor", 1, "price", 1000, "capacity", 2);
        send("POST", "/api/v1/demo/rooms", room, one).expect(201);
        assertEquals(before, send("GET", "/api/v1/demo/rooms", null, two).expect(200).body().size());
        assertEquals(0, get("staff", "/rooms").expect(200).body().size());
        send("GET", "/api/v1/rooms", null, one).expect(403);
        send("GET", "/api/v1/demo/rooms", null, token("admin")).expect(403);
        send("POST", "/api/v1/demo/rooms", room, two).expect(403);
        send("DELETE", "/api/v1/demo/session", null, one).expect(204);
        send("GET", "/api/v1/demo/rooms", null, one).expect(401);
    }

    @Test
    void aLostDatabaseIsReportedAndTheHotelRecovers() throws Exception {
        String staff = token("staff"), name = DB.getDatabaseName();
        try (var server = DriverManager.getConnection(jdbcUrl("template1"), DB.getUsername(), DB.getPassword()); var sql = server.createStatement()) {
            sql.execute("ALTER DATABASE " + name + " ALLOW_CONNECTIONS false");
            try {
                sql.execute("SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname='" + name + "'");
                var down = send("GET", "/api/v1/bookings", null, staff).expect(503);
                assertFalse(down.body().toString().toLowerCase(Locale.ROOT).contains("sql"));
                send("GET", "/actuator/health", null, null).expect(503);
                send("GET", "/actuator/health/readiness", null, null).expect(503);
                // Still alive: restarting the server would not bring a database back.
                send("GET", "/actuator/health/liveness", null, null).expect(200);
                send("POST", "/api/v1/auth/register", registration("later@example.test"), null).expect(503);
            } finally {
                sql.execute("ALTER DATABASE " + name + " ALLOW_CONNECTIONS true");
            }
        }
        send("GET", "/api/v1/bookings", null, staff).expect(200);
        assertEquals("UP", send("GET", "/actuator/health/readiness", null, null).expect(200).text("status"));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM grandazure_hotels.admin_logins WHERE email='later@example.test'", Integer.class));
    }
}
