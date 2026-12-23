package com.grandazure.backend;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

/** Reservations, arrivals and departures. */
class StayTest extends HotelTest {
    private String roomStatus(long room) {
        return db.queryForObject("SELECT status FROM rooms WHERE room_id=?", String.class, room);
    }

    private boolean recorded(String action, long booking) {
        return db.queryForObject("SELECT count(*) FROM staff_audit WHERE action=? AND target_id=?", Integer.class, action, booking) == 1;
    }

    @Test
    void aRoomIsNeverPromisedTwice() {
        long room = room();
        var first = reserve(room, today(), today().plusDays(3)).expect(201);
        same("3000", first.money("totalAmount"));
        reserve(room, today().plusDays(2), today().plusDays(4)).expect(409);
        reserve(room, today().plusDays(3), today().plusDays(4)).expect(201);
        reserve(room, today().plusDays(6), today().plusDays(6)).expect(400);
        reserve(room, today().minusDays(2), today().minusDays(1)).expect(400);
    }

    @Test
    void onlyOneOfManyPeopleBookingAtOnceSucceeds() throws Exception {
        long room = room();
        token("staff");
        var pool = Executors.newFixedThreadPool(6);
        try {
            var start = new CountDownLatch(1);
            var tries = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 6; i++) tries.add(pool.submit(() -> {
                start.await();
                return reserve(room, today().plusDays(1), today().plusDays(3)).status();
            }));
            start.countDown();
            var answers = new ArrayList<Integer>();
            for (var t : tries) answers.add(t.get(60, TimeUnit.SECONDS));
            assertEquals(1, Collections.frequency(answers, 201), answers::toString);
            assertEquals(5, Collections.frequency(answers, 409), answers::toString);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aLateGuestKeepsTheBookedStay() {
        long room = room(), booking = bookingFrom(room, -1, 3);
        var stay = checkIn(booking).expect(200);
        assertEquals(today().minusDays(1).toString(), stay.text("checkIn"));
        assertEquals(today().plusDays(2).toString(), stay.text("checkOut"));
        same("3000", stay.money("totalAmount"));
        assertFalse(stay.first().get("actualCheckIn").isNull());
        assertEquals("OCCUPIED", roomStatus(room));
        assertTrue(recorded("LATE_CHECK_IN", booking));
        checkIn(booking).expect(409);
    }

    @Test
    void anArrivalIsRefusedWhenTheStayOrRoomIsNotRight() {
        checkIn(bookingFrom(room(), 1, 2)).expect(409);
        checkIn(bookingFrom(room(), -3, 2)).expect(409);
        long cancelled = bookingFrom(room(), -1, 3);
        post("staff", "/bookings/" + cancelled + "/cancel", null).expect(200);
        checkIn(cancelled).expect(409);
        long dirty = room(), booking = bookingFrom(dirty, 0, 1);
        db.update("UPDATE rooms SET status='CLEANING' WHERE room_id=?", dirty);
        checkIn(booking).expect(409);
        assertEquals("CONFIRMED", db.queryForObject("SELECT booking_status FROM bookings WHERE booking_id=?", String.class, booking));
        checkIn(987654321).expect(404);
    }

    @Test
    void leavingEarlyFreesTheRoomAndKeepsTheBookedDates() {
        long room = room(), booking = bookingFrom(room, -1, 5);
        checkIn(booking).expect(200);
        checkOut(booking).expect(409);
        operation("staff", "open-folio", "bookingId", booking).expect(200);
        same("5600", bill(booking).money("due"));
        operation("staff", "finalize", "bookingId", booking, "earlyDeparture", "true").expect(409);
        pay(booking, "5600");
        operation("staff", "finalize", "bookingId", booking).expect(409);
        operation("staff", "finalize", "bookingId", booking, "earlyDeparture", "true").expect(200);
        operation("staff", "finalize", "bookingId", booking, "earlyDeparture", "true").expect(409);

        var left = checkOut(booking).expect(200);
        assertEquals(today().plusDays(4).toString(), left.text("checkOut"));
        assertEquals(today().toString(), left.text("roomHeldUntil"));
        same("5000", left.money("totalAmount"));
        assertFalse(left.first().get("actualCheckOut").isNull());
        assertEquals("CLEANING", roomStatus(room));
        assertEquals(1, db.queryForObject("SELECT count(*) FROM ga_tasks WHERE room_id=? AND kind='HOUSEKEEPING'", Integer.class, room));
        assertEquals(1, db.queryForObject("SELECT count(*) FROM ga_invoices WHERE booking_id=?", Integer.class, booking));
        assertTrue(recorded("EARLY_INVOICE_ISSUED", booking));
        assertTrue(recorded("EARLY_CHECK_OUT", booking));
        checkOut(booking).expect(409);
        reserve(room, today().plusDays(1), today().plusDays(3)).expect(201);
    }

    /** A busy day: the desk pages through arrivals and departures on the server, so nobody is lost behind newer bookings. */
    @Test
    void everyArrivalAndDepartureIsFoundPageByPage() {
        var due = new HashSet<Long>();
        due.add(bookingFrom(room(), -1, 3));
        for (int i = 0; i < 54; i++) due.add(bookingFrom(room(), 0, 2));
        for (int i = 0; i < 5; i++) bookingFrom(room(), 1, 2);
        String arriving = "status=CONFIRMED&to=" + today();
        assertEquals(55, get("staff", "/operations/folios-count?" + arriving).expect(200).first().get("total").asInt());
        var found = new HashSet<Long>();
        for (int offset = 0; offset < 100; offset += 50) {
            var page = get("staff", "/operations/folios?limit=50&offset=" + offset + "&" + arriving).expect(200).body();
            assertEquals(offset == 0 ? 50 : 5, page.size());
            for (var b : page) found.add(b.get("booking_id").asLong());
        }
        assertEquals(due, found);

        long leaving = bookingFrom(room(), -2, 2), overdue = bookingFrom(room(), -4, 2), staying = bookingFrom(room(), -1, 4);
        for (long b : List.of(leaving, overdue, staying)) db.update("UPDATE bookings SET booking_status='CHECKED_IN' WHERE booking_id=?", b);
        var out = new HashSet<Long>();
        for (var b : get("staff", "/operations/folios?status=CHECKED_IN&checkOutBy=" + today()).expect(200).body()) out.add(b.get("booking_id").asLong());
        assertEquals(Set.of(leaving, overdue), out);
        get("staff", "/operations/folios?checkOutBy=soon").expect(400);
    }

    @Test
    void aRoomGoesFromGuestToCleaningToReady() {
        long room = room(), booking = bookingFrom(room, -2, 2);
        db.update("UPDATE bookings SET booking_status='CHECKED_IN' WHERE booking_id=?", booking);
        db.update("UPDATE rooms SET status='OCCUPIED' WHERE room_id=?", room);
        send("PUT", "/api/v1/rooms/" + room + "/status", Map.of("status", "AVAILABLE"), token("admin")).expect(409);
        checkOut(booking).expect(409);
        operation("staff", "open-folio", "bookingId", booking).expect(200);
        pay(booking, "2240");
        operation("staff", "finalize", "bookingId", booking).expect(200);
        checkOut(booking).expect(200);
        assertEquals("CLEANING", roomStatus(room));
        assertTrue(recorded("CHECK_OUT", booking));
        operation("staff", "room-ready", "roomId", room).expect(200);
        assertEquals("AVAILABLE", roomStatus(room));
    }
}
