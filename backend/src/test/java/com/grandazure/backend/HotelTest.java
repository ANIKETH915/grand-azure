package com.grandazure.backend;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The real application over HTTP on a PostgreSQL that exists only for the test run.
 * Needs Docker; without it these tests are reported as skipped.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("postgres")
@Testcontainers(disabledWithoutDocker = true)
abstract class HotelTest {
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16-alpine");
    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    static final String ORIGIN = "https://hotel.test";
    private static final String PASSWORD = random(24);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder passwords;

    static String jdbcUrl(String database) {
        return "jdbc:postgresql://127.0.0.1:" + DB.getMappedPort(5432) + "/" + database + "?sslmode=disable";
    }

    private static String random(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry p) {
        DB.start();
        String secret = random(48);
        p.add("GRANDAZURE_DB_URL", () -> jdbcUrl(DB.getDatabaseName()));
        p.add("GRANDAZURE_DB_USER", DB::getUsername);
        p.add("GRANDAZURE_DB_PASSWORD", DB::getPassword);
        p.add("GRANDAZURE_DB_MIGRATE", () -> "true");
        p.add("GRANDAZURE_DB_MAX_POOL_SIZE", () -> "8");
        p.add("GRANDAZURE_JWT_SECRET", () -> secret);
        p.add("GRANDAZURE_DEMO_ENABLED", () -> "true");
        p.add("GRANDAZURE_ALLOWED_ORIGINS", () -> ORIGIN);
        p.add("GRANDAZURE_BOOTSTRAP_ADMIN", () -> "false");
    }

    @BeforeEach
    void emptyHotel() {
        db.execute("TRUNCATE payments,ga_refunds,ga_invoices,ga_closings,ga_charges,ga_folios,ga_tasks,bookings,rooms,customers,staff_audit,grandazure_hotels.registration_events,grandazure_demo.creation_events CASCADE");
        for (String id : db.queryForList("SELECT workspace_id::text FROM grandazure_demo.workspaces", String.class)) db.query("SELECT grandazure_demo.release_workspace(?::uuid)", r -> {}, id);
        for (String who : List.of("admin", "staff")) {
            if (db.queryForObject("SELECT count(*) FROM staff_accounts WHERE username=?", Integer.class, who) == 0)
                db.update("INSERT INTO staff_accounts(username,password_hash,full_name,role) VALUES (?,?,?,?)", who, passwords.encode(PASSWORD), "Test " + who, who.toUpperCase(Locale.ROOT));
        }
        for (var s : Map.of("hotel_name", "Test Hotel", "hotel_address", "1 Test Road", "room_tax_pct", "12").entrySet())
            db.update("INSERT INTO app_settings(setting_key,setting_value) VALUES (?,?) ON CONFLICT(setting_key) DO UPDATE SET setting_value=excluded.setting_value", s.getKey(), s.getValue());
    }

    record Reply(int status, JsonNode body, HttpHeaders headers) {
        Reply expect(int wanted) {
            assertEquals(wanted, status, () -> "Unexpected answer: " + body);
            return this;
        }

        BigDecimal money(String field) {
            return new BigDecimal(first().get(field).asString());
        }

        JsonNode first() {
            return body.isArray() ? body.get(0) : body;
        }

        String text(String field) {
            return first().get(field).asString();
        }
    }

    Reply send(String method, String path, Object body, String token, String... headers) {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(40)).header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body instanceof String s ? s : JSON.writeValueAsString(body)));
        if (token != null) request.header("Authorization", "Bearer " + token);
        for (int i = 0; i < headers.length; i += 2) request.header(headers[i], headers[i + 1]);
        try {
            var r = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Reply(r.statusCode(), r.headers().firstValue("Content-Type").orElse("").contains("json") ? JSON.readTree(r.body()) : JSON.nullNode(), r.headers());
        } catch (java.io.IOException | InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    Reply login(String who, String password) {
        return send("POST", "/api/v1/auth/login", Map.of("accountType", "STAFF", "identifier", who, "password", password), null);
    }

    record Hotel(String id, String email, String admin) {}

    /** What a visitor sends to open a hotel. */
    static Map<String, String> registration(String email) {
        return new HashMap<>(Map.of("fullName", "Asha Rao", "hotelName", "Sea View", "email", email, "location", "1 Beach Road, Goa", "password", PASSWORD, "confirmPassword", PASSWORD));
    }

    Hotel newHotel() {
        String email = "owner-" + UUID.randomUUID() + "@example.test";
        var made = send("POST", "/api/v1/auth/register", registration(email), null).expect(201);
        return new Hotel(made.body().get("account").get("hotelId").asString(), email, made.text("accessToken"));
    }

    Reply loginTo(String hotel, String who, String password) {
        return send("POST", "/api/v1/auth/login", Map.of("accountType", "STAFF", "hotelId", hotel, "identifier", who, "password", password), null);
    }

    String demo(String role) {
        return send("POST", "/api/v1/demo/session", Map.of("role", role), null).expect(200).text("accessToken");
    }

    String token(String who) {
        return TOKENS.computeIfAbsent(who, w -> login(w, PASSWORD).expect(200).text("accessToken"));
    }

    static String password() {
        return PASSWORD;
    }

    Reply get(String who, String path) {
        return send("GET", "/api/v1" + path, null, token(who));
    }

    Reply post(String who, String path, Object body) {
        return send("POST", "/api/v1" + path, body, token(who));
    }

    /** One operation. A payment, charge or refund gets a new request id unless the test gives one. */
    Reply operation(String who, String action, Object... fields) {
        var body = new HashMap<String, String>();
        if (Set.of("payment", "charge", "refund").contains(action)) body.put("requestId", UUID.randomUUID().toString());
        for (int i = 0; i < fields.length; i += 2) body.put(fields[i].toString(), fields[i + 1].toString());
        return post(who, "/operations/" + action, body);
    }

    Reply bill(long booking) {
        return get("staff", "/operations/bill?bookingId=" + booking);
    }

    static LocalDate today() {
        return LocalDate.now(INDIA);
    }

    long room() {
        return db.queryForObject("INSERT INTO rooms(room_number,room_type,floor,price,capacity) VALUES (?,'DELUXE',1,1000,2) RETURNING room_id", Long.class, "T" + UUID.randomUUID().toString().substring(0, 6));
    }

    long guest() {
        return db.queryForObject("INSERT INTO customers(full_name,email) VALUES ('Test Guest',?) RETURNING customer_id", Long.class, UUID.randomUUID() + "@example.test");
    }

    Reply reserve(long room, LocalDate in, LocalDate out) {
        return post("staff", "/bookings", Map.of("roomId", room, "customerId", guest(), "checkIn", in.toString(), "checkOut", out.toString(), "guestCount", 1));
    }

    /** A reservation as it looks when its arrival was some days ago; the API itself only takes new dates. */
    long bookingFrom(long room, int startsInDays, int nights) {
        return db.queryForObject("INSERT INTO bookings(customer_id,room_id,check_in,check_out,guest_count,nightly_rate,total_amount) VALUES (?,?,?,?,1,1000,?) RETURNING booking_id",
                Long.class, guest(), room, today().plusDays(startsInDays), today().plusDays(startsInDays + nights), 1000 * nights);
    }

    Reply checkIn(long booking) {
        return post("staff", "/bookings/" + booking + "/check-in", null);
    }

    Reply checkOut(long booking) {
        return post("staff", "/bookings/" + booking + "/check-out", null);
    }

    void pay(long booking, String amount) {
        operation("staff", "payment", "bookingId", booking, "amount", amount, "method", "CASH", "reference", "T-" + UUID.randomUUID()).expect(200);
    }

    static void same(String wanted, BigDecimal actual) {
        assertEquals(0, new BigDecimal(wanted).compareTo(actual), () -> "Expected " + wanted + " but was " + actual);
    }
}
