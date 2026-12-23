package com.grandazure.backend.service.reservation;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.AuthService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.sql.SQLException;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

abstract class ReservationSupport {
    static final ZoneId HOTEL_ZONE = ZoneId.of("Asia/Kolkata");
    static final Set<String> TYPES = Set.of("STANDARD", "DELUXE", "SUITE", "LUXURY_SUITE", "PRESIDENTIAL_SUITE");
    static final String ROOM_COLUMNS = "room_id,room_number,room_type,floor,price,capacity,status";
    static final String BOOKING_COLUMNS = "booking_id,customer_id,room_id,check_in,check_out,guest_count,nightly_rate,total_amount,booking_status,payment_status,actual_check_in,actual_check_out,room_held_until";
    static final RowMapper<Room> ROOM = (r, i) -> new Room(r.getLong(1), r.getString(2), r.getString(3), r.getInt(4), r.getBigDecimal(5), r.getInt(6), r.getString(7));
    static final RowMapper<Booking> BOOKING = (r, i) -> new Booking(r.getLong(1), r.getLong(2), r.getLong(3), r.getObject(4, LocalDate.class), r.getObject(5, LocalDate.class), r.getInt(6), r.getBigDecimal(7), r.getBigDecimal(8), r.getString(9), r.getString(10), instant(r.getTimestamp(11)), instant(r.getTimestamp(12)), r.getObject(13, LocalDate.class));
    static final RowMapper<Guest> GUEST = (r, i) -> new Guest(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5));
    final JdbcTemplate jdbc;
    final AuthService auth;

    ReservationSupport(JdbcTemplate jdbc, AuthService auth) {
        this.jdbc = jdbc;
        this.auth = auth;
    }

    static ResponseStatusException fail(HttpStatus status) {
        return new ResponseStatusException(status);
    }

    static ResponseStatusException bad() {
        return fail(HttpStatus.BAD_REQUEST);
    }

    static ResponseStatusException conflict() {
        return fail(HttpStatus.CONFLICT);
    }

    static ResponseStatusException bad(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    private static Instant instant(java.sql.Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    static LocalDate today() {
        return LocalDate.now(HOTEL_ZONE);
    }

    static long id(Long value) {
        if (value == null || value <= 0) throw bad();
        return value;
    }

    static int guests(Integer n) {
        if (n == null || n<1 || n> 20) throw bad("Guests per room must be between 1 and 20.");
        return n;
    }

    static long nights(LocalDate start, LocalDate end) {
        LocalDate now = today();
        if (start == null || end == null) throw bad("Choose both the check-in and check-out dates.");
        if (start.isBefore(now)) throw bad("The check-in date cannot be in the past.");
        if (start.isAfter(now.plusYears(2))) throw bad("The check-in date can be at most 2 years ahead.");
        if (!end.isAfter(start)) throw bad("The check-out date must be after the check-in date.");
        if (end.isAfter(start.plusDays(30))) throw bad("A stay can be at most 30 nights.");
        return ChronoUnit.DAYS.between(start, end);
    }

    static String text(String s, int max) {
        if (s == null || s.isBlank() || s.length()> max || s.codePoints().anyMatch(Character::isISOControl)) throw bad();
        return s.strip();
    }

    static BigDecimal rate(BigDecimal n) {
        if (n == null || n.signum() <= 0 || n.compareTo(new BigDecimal("9999999999.99"))> 0 || n.scale()> 2 || n.scale() < -10) throw bad("Enter a room rate above zero with at most 2 decimals.");
        return n.setScale(2, RoundingMode.UNNECESSARY);
    }

    static <T> T one(List<T> rows) {
        if (rows.isEmpty()) throw fail(HttpStatus.NOT_FOUND);
        return rows.get(0);
    }

    static void page(int limit, int offset) {
        if (limit<1 || limit> 100 || offset<0 || offset> 10_000_000) throw bad();
    }

    static String filterText(String s) {
        if (s == null || s.isBlank()) return null;
        String clean = s.strip();
        if (clean.length() > 120 || clean.codePoints().anyMatch(Character::isISOControl)) throw bad();
        return clean;
    }

    static String likePattern(String raw) {
        String escaped = raw.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    static LocalDate filterDate(LocalDate d) {
        if (d != null && (d.getYear() < 1900 || d.getYear() > 2100)) throw bad();
        return d;
    }

    AuthService.Identity actor(String subject, String... roles) {
        var who = auth.identity(subject);
        if (who.mustChangePassword() || !Arrays.asList(roles).contains(who.role())) throw fail(HttpStatus.FORBIDDEN);
        return who;
    }

    void event(AuthService.Identity who, String action, long bookingId) {
        jdbc.update("INSERT INTO staff_audit(actor_id,action,target_kind,target_id) VALUES (?,?,'BOOKING',?)", Long.parseLong(who.subject().substring(6)), action, bookingId);
    }

    Room room(long id, boolean lock) {
        return one(jdbc.query("SELECT " + ROOM_COLUMNS + " FROM rooms WHERE room_id=?" + (lock ? " FOR UPDATE" : ""), ROOM, id));
    }

    Booking booking(long id, boolean lock) {
        return one(jdbc.query("SELECT " + BOOKING_COLUMNS + " FROM bookings WHERE booking_id=?" + (lock ? " FOR UPDATE" : ""), BOOKING, id));
    }

    // Every operational mutation locks the room first, then the booking. Room assignment is immutable in this phase.

    Booking lockedBooking(long id) {
        Booking snapshot = booking(id, false);
        room(snapshot.roomId(), true);
        return booking(id, true);
    }

    static void mapConstraint(DataIntegrityViolationException ex, String reason) {
        for (Throwable t = ex; t != null; t = t.getCause()) if (t instanceof SQLException s && Set.of("23505", "23P01").contains(s.getSQLState())) throw conflict(reason);
        throw ex;
    }
}
