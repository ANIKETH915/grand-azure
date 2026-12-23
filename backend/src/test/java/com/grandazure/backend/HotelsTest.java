package com.grandazure.backend;

import static org.junit.jupiter.api.Assertions.*;

import com.grandazure.backend.service.DemoSessions;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Many hotels on one server: opening one, its own staff, and walls between them and the demos. */
class HotelsTest extends HotelTest {
    private static final String TEMPORARY = "Given-by-hand-1", OWN = "Chosen-myself-2";
    @Autowired DemoSessions demos;

    private Reply as(String token, String method, String path, Object body) {
        return send(method, "/api/v1" + path, body, token);
    }

    private long staff(String admin, String id) {
        return as(admin, "POST", "/staff", Map.of("username", id, "fullName", "Ravi", "department", "Front office", "temporaryPassword", TEMPORARY)).expect(201).body().get("staffId").asLong();
    }

    private int hotels() {
        return db.queryForObject("SELECT count(*) FROM grandazure_hotels.hotels", Integer.class);
    }

    private int schemas() {
        return db.queryForObject("SELECT count(*) FROM pg_namespace WHERE nspname LIKE 'ga\\_h\\_%'", Integer.class);
    }

    @Test
    void aNewHotelStartsEmptyAndEveryPageOpens() {
        var form = registration("Asha." + UUID.randomUUID() + "@Example.test");
        form.putAll(Map.of("role", "STAFF", "hotelId", "GRANDAZURE", "schema", "public"));
        room();
        var made = send("POST", "/api/v1/auth/register", form, null).expect(201);
        var account = made.body().get("account");
        assertEquals("ADMIN", account.get("role").asString());
        assertEquals("Sea View", account.get("hotelName").asString());
        assertTrue(account.get("hotelId").asString().matches("SEAV[0-9]{4}"));
        String admin = login(" " + form.get("email").toUpperCase(Locale.ROOT) + " ", password()).expect(200).text("accessToken");
        for (String list : List.of("/rooms", "/guests", "/bookings", "/operations/folios", "/operations/catalog", "/operations/inventory", "/operations/movements", "/operations/tasks?kind=HOUSEKEEPING", "/operations/floor?floor=1", "/operations/rules",
                "/operations/pricing?date=" + today(), "/operations/calendar?from=" + today() + "&to=" + today().plusDays(7), "/rooms/available?checkIn=" + today() + "&checkOut=" + today().plusDays(1)))
            assertEquals(0, as(admin, "GET", list, null).expect(200).body().size(), list);
        for (String page : List.of("/auth/me", "/operations/settings", "/operations/folios-count", "/operations/closing", "/operations/analytics?from=" + today() + "&to=" + today())) as(admin, "GET", page, null).expect(200);
        assertEquals(1, as(admin, "GET", "/staff", null).expect(200).body().size());
        assertEquals("HOTEL_REGISTERED", as(admin, "GET", "/audit", null).expect(200).text("action"));
        assertEquals(1, get("staff", "/rooms").body().size());
    }

    @Test
    void aHotelIsOpenedCompletelyOrNotAtAll() {
        int before = hotels(), schemas = schemas();
        for (var wrong : List.of(Map.of("email", "no-address"), Map.of("fullName", " "), Map.of("hotelName", "x".repeat(121)), Map.of("location", ""), Map.of("phone", "call me"), Map.of("password", "short", "confirmPassword", "short"),
                Map.of("confirmPassword", "something else"), Map.of("password", "aaaaaaaaaaaaaaa", "confirmPassword", "aaaaaaaaaaaaaaa"), Map.of("password", "x1Y2z3".repeat(13), "confirmPassword", "x1Y2z3".repeat(13)))) {
            var form = registration("wrong@example.test");
            form.putAll(wrong);
            send("POST", "/api/v1/auth/register", form, null).expect(400);
        }
        // The very last step fails, after the tables, the account and the settings are there.
        db.execute("ALTER TABLE grandazure_hotels.registration_events ADD CONSTRAINT broken CHECK (false) NOT VALID");
        try {
            var failed = send("POST", "/api/v1/auth/register", registration("half@example.test"), null).expect(409);
            assertFalse(failed.body().toString().contains("broken"));
        } finally {
            db.execute("ALTER TABLE grandazure_hotels.registration_events DROP CONSTRAINT broken");
        }
        assertEquals(before, hotels());
        assertEquals(schemas, schemas());
        assertEquals(0, db.queryForObject("SELECT count(*) FROM grandazure_hotels.admin_logins WHERE email IN ('wrong@example.test','half@example.test')", Integer.class));
        send("POST", "/api/v1/auth/register", registration("half@example.test"), null).expect(201);
        assertTrue(send("POST", "/api/v1/auth/register", registration("HALF@example.test"), null).expect(409).text("error").contains("already an account"));
    }

    @Test
    void twoClicksOpenOneHotelAndNobodyOpensMany() throws Exception {
        int before = hotels();
        var many = Executors.newFixedThreadPool(5);
        try {
            var answers = many.invokeAll(IntStream.range(0, 5).<Callable<Integer>>mapToObj(i -> () -> send("POST", "/api/v1/auth/register", registration("twice-" + before + "@example.test"), null).status()).toList());
            var codes = new ArrayList<Integer>();
            for (var a : answers) codes.add(a.get());
            Collections.sort(codes);
            assertEquals(List.of(201, 409, 409, 409, 409), codes);
        } finally {
            many.shutdown();
        }
        assertEquals(before + 1, hotels());
        newHotel();
        newHotel();
        send("POST", "/api/v1/auth/register", registration("fourth@example.test"), null).expect(429);
        assertEquals(before + 3, hotels());
    }

    @Test
    void onlyTheHotelsAdministratorAddsStaff() {
        var hotel = newHotel();
        var person = Map.of("username", "Ravi.K", "fullName", "Ravi", "temporaryPassword", TEMPORARY);
        send("POST", "/api/v1/staff", person, null).expect(401);
        send("POST", "/api/v1/staff-requests", person, null).expect(401);
        as(hotel.admin(), "POST", "/staff", Map.of("username", "boss", "fullName", "Boss", "role", "ADMIN", "temporaryPassword", TEMPORARY)).expect(403);
        long id = as(hotel.admin(), "POST", "/staff", person).expect(201).body().get("staffId").asLong();
        as(hotel.admin(), "POST", "/staff", person).expect(409);
        login("ravi.k", TEMPORARY).expect(401);
        loginTo("NOSUCH1", "ravi.k", TEMPORARY).expect(401);

        var first = loginTo(hotel.id().toLowerCase(Locale.ROOT) + " ", "RAVI.K", TEMPORARY).expect(200);
        String temporary = first.text("accessToken");
        assertTrue(first.body().get("account").get("mustChangePassword").asBoolean());
        as(temporary, "GET", "/bookings", null).expect(403);
        as(temporary, "GET", "/operations/folios", null).expect(403);
        as(temporary, "POST", "/auth/password", Map.of("currentPassword", TEMPORARY, "newPassword", OWN)).expect(200);
        as(temporary, "GET", "/auth/me", null).expect(401);
        String desk = loginTo(hotel.id(), "ravi.k", OWN).expect(200).text("accessToken");
        as(desk, "GET", "/bookings", null).expect(200);
        for (String path : List.of("/staff", "/audit", "/operations/settings", "/operations/analytics?from=" + today() + "&to=" + today())) as(desk, "GET", path, null).expect(403);
        as(desk, "POST", "/staff", person).expect(403);
        as(desk, "PUT", "/staff/" + id, person).expect(403);

        as(hotel.admin(), "POST", "/staff/" + id + "/reset-password", Map.of("temporaryPassword", TEMPORARY)).expect(200);
        as(desk, "GET", "/bookings", null).expect(401);
        as(hotel.admin(), "PUT", "/staff/" + id + "/active", Map.of("active", false)).expect(200);
        loginTo(hotel.id(), "ravi.k", TEMPORARY).expect(401);
        assertEquals(1, as(hotel.admin(), "GET", "/staff?active=false&q=ravi", null).expect(200).body().size());
        assertEquals(0, as(hotel.admin(), "GET", "/staff?active=true&q=ravi", null).expect(200).body().size());
        // No answer ever carries a password or its hash.
        assertFalse(as(hotel.admin(), "GET", "/staff", null).body().toString().matches("(?s).*(\\$2|assword\":\").*"));
    }

    @Test
    void oneHotelCannotReachAnother() {
        var a = newHotel();
        var b = newHotel();
        long person = staff(a.admin(), "desk");
        staff(b.admin(), "desk");
        long room = as(a.admin(), "POST", "/rooms", Map.of("roomNumber", "1", "roomType", "SUITE", "floor", 1, "price", 1000, "capacity", 2)).expect(201).body().get("roomId").asLong();
        long guest = as(a.admin(), "POST", "/guests", Map.of("fullName", "Private Guest", "email", "private@example.test")).expect(201).body().get("customerId").asLong();
        long booking = as(a.admin(), "POST", "/bookings", Map.of("roomId", room, "customerId", guest, "checkIn", today().toString(), "checkOut", today().plusDays(1).toString(), "guestCount", 1)).expect(201).body().get("bookingId").asLong();
        assertTrue(as(a.admin(), "POST", "/operations/open-folio", Map.of("bookingId", "" + booking)).expect(409).text("error").contains("room tax"));
        as(a.admin(), "POST", "/operations/settings-save", Map.of("hotelName", "Sea View", "hotelAddress", "Goa", "roomTaxPct", "12", "checkInTime", "14:00", "checkOutTime", "11:00")).expect(200);
        as(a.admin(), "POST", "/bookings/" + booking + "/check-in", null).expect(200);
        as(a.admin(), "POST", "/operations/payment", Map.of("bookingId", "" + booking, "amount", "1120", "method", "CASH", "reference", "SAME-REF", "requestId", UUID.randomUUID().toString())).expect(200);
        as(a.admin(), "POST", "/operations/finalize", Map.of("bookingId", "" + booking, "earlyDeparture", "true")).expect(200);
        as(a.admin(), "POST", "/operations/close-day", Map.of("counted", "1120", "notes", "Done")).expect(200);

        for (String other : List.of(b.admin(), token("admin"))) {
            for (String one : List.of("/bookings/" + booking, "/operations/bill?bookingId=" + booking, "/operations/invoice/" + booking)) as(other, "GET", one, null).expect(404);
            for (String step : List.of("cancel", "check-in", "check-out")) as(other, "POST", "/bookings/" + booking + "/" + step, null).expect(404);
            as(other, "PUT", "/rooms/" + room + "/status", Map.of("status", "MAINTENANCE")).expect(404);
            as(other, "PUT", "/guests/" + guest, Map.of("fullName", "Changed", "email", "changed@example.test")).expect(404);
            as(other, "POST", "/operations/payment", Map.of("bookingId", "" + booking, "amount", "1", "method", "CASH", "reference", "X", "requestId", UUID.randomUUID().toString())).expect(404);
            as(other, "POST", "/operations/refund", Map.of("paymentId", "1", "amount", "1", "reason", "x", "requestId", UUID.randomUUID().toString())).expect(404);
            for (String list : List.of("/rooms", "/guests?q=private", "/bookings", "/operations/folios")) assertEquals(0, as(other, "GET", list, null).expect(200).body().size(), list);
            var money = as(other, "GET", "/operations/closing", null).expect(200).body();
            assertEquals(today().toString(), money.get(0).get("from").asString());
            same("0", new java.math.BigDecimal(money.get(0).get("collections").asString()));
        }
        assertEquals("Private Guest", as(a.admin(), "GET", "/guests", null).text("fullName"));
        // The same staff ID in two hotels is two people, and each password opens only its own.
        as(b.admin(), "PUT", "/staff/" + person + "/active", Map.of("active", false)).expect(200);
        loginTo(b.id(), "desk", TEMPORARY).expect(401);
        loginTo(a.id(), "desk", TEMPORARY).expect(200);
        // Demo and hotel sessions do not open each other's doors.
        String visitor = demo("ADMIN");
        as(visitor, "GET", "/bookings/" + booking, null).expect(403);
        as(a.admin(), "GET", "/demo/bookings", null).expect(403);
        assertFalse(as(visitor, "GET", "/demo/guests", null).expect(200).body().toString().contains("Private Guest"));
    }

    @Test
    void bothDemosWorkWithoutAnAccountAndDemoStaffStayInTheDemo() {
        String admin = demo("ADMIN"), desk = demo("STAFF");
        for (String view : List.of("rooms", "guests", "bookings", "operations/folios", "operations/tasks?kind=HOUSEKEEPING", "operations/inventory")) for (String who : List.of(admin, desk)) as(who, "GET", "/demo/" + view, null).expect(200);
        for (String view : List.of("operations/settings", "operations/closing", "operations/rules", "audit", "staff")) {
            as(admin, "GET", "/demo/" + view, null).expect(200);
            as(desk, "GET", "/demo/" + view, null).expect(403);
        }
        var person = Map.of("username", "helper", "fullName", "Demo Helper", "temporaryPassword", TEMPORARY);
        long id = as(admin, "POST", "/demo/staff", person).expect(201).body().get("staffId").asLong();
        as(admin, "PUT", "/demo/staff/" + id + "/active", Map.of("active", false)).expect(200);
        as(desk, "POST", "/demo/staff", person).expect(403);
        login("helper", TEMPORARY).expect(401);
        assertFalse(get("admin", "/staff").body().toString().contains("Demo Helper"));
        assertEquals(1, as(demo2(desk), "GET", "/demo/staff", null).expect(200).body().size());
    }

    /** Gives the visitor's second place back and opens another administrator demo in it. */
    private String demo2(String old) {
        as(old, "DELETE", "/demo/session", null).expect(204);
        return demo("ADMIN");
    }

    @Test
    void aFinishedDemoIsShutAndDeletedAndHotelsAreNot() {
        var hotel = newHotel();
        String admin = demo("ADMIN"), desk = demo("STAFF");
        send("POST", "/api/v1/demo/session", Map.of("role", "STAFF"), null).expect(429);
        // Two hours pass for both. The table itself does not let anyone move the time.
        assertThrows(org.springframework.dao.DataAccessException.class, () -> db.update("UPDATE grandazure_demo.workspaces SET role='ADMIN'"));
        db.execute("SET session_replication_role=replica; UPDATE grandazure_demo.workspaces SET created_at=created_at-interval '2 hours',expires_at=expires_at-interval '2 hours'; SET session_replication_role=DEFAULT");
        for (String ended : List.of(admin, desk)) as(ended, "GET", "/demo/rooms", null).expect(401);
        // Demos left over from before do not keep a new visitor out, even before the clean-up runs.
        String next = demo("ADMIN");
        assertEquals(1, db.queryForObject("SELECT count(*) FROM pg_namespace WHERE nspname LIKE 'ga\\_dw\\_%'", Integer.class));
        db.execute("SET session_replication_role=replica; UPDATE grandazure_demo.workspaces SET created_at=created_at-interval '2 hours',expires_at=expires_at-interval '2 hours'; SET session_replication_role=DEFAULT");
        demos.reapWhenDue();
        demos.reapExpired();
        assertEquals(0, db.queryForObject("SELECT count(*) FROM pg_namespace WHERE nspname LIKE 'ga\\_dw\\_%'", Integer.class));
        as(next, "GET", "/demo/rooms", null).expect(401);
        as(hotel.admin(), "GET", "/staff", null).expect(200);
    }
}
