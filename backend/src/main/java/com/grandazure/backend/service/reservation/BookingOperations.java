package com.grandazure.backend.service.reservation;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.AuthService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

public final class BookingOperations extends ReservationSupport {
    private static final String DATES_TAKEN = "The room is already booked for these dates.";

    public BookingOperations(JdbcTemplate jdbc, AuthService auth) {
        super(jdbc, auth);
    }

    private void editable(Booking b) {
        if (!b.bookingStatus().equals("CONFIRMED") || !b.paymentStatus().equals("PENDING") || b.checkIn().isBefore(today()) || Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM payments WHERE booking_id=?) OR EXISTS(SELECT 1 FROM ga_charges WHERE booking_id=?) OR EXISTS(SELECT 1 FROM ga_folios WHERE booking_id=? AND discount>0)", Boolean.class, b.bookingId(), b.bookingId(), b.bookingId()))) throw conflict("This reservation can no longer be changed: it has started, was closed, or already has charges, a discount or payments.");
    }

    private static void roomFits(Room r, int count) {
        if (r.status().equals("MAINTENANCE")) throw conflict("This room is out of use for maintenance.");
        if (count> r.capacity()) throw conflict("This room allows at most " + r.capacity() + " guests.");
    }

    /** extra: a column that records when this happened, or "" when there is none. */
    private Booking setBookingState(long id, String state, String extra) {
        return one(jdbc.query("UPDATE bookings SET booking_status=?" + extra + " WHERE booking_id=? RETURNING " + BOOKING_COLUMNS, BOOKING, state, id));
    }

    private static final String QUALIFIED_BOOKING_COLUMNS = "b.booking_id,b.customer_id,b.room_id,b.check_in,b.check_out,b.guest_count,b.nightly_rate,b.total_amount,b.booking_status,b.payment_status,b.actual_check_in,b.actual_check_out,b.room_held_until";

    public List<Booking> bookings(String subject, int limit, int offset) {
        return bookings(subject, null, null, null, null, null, null, null, null, null, null, limit, offset);
    }

    public List<Booking> bookings(String subject, String q, String status, Long customerId, Long bookingId, String roomNumber, Integer year, LocalDate from, LocalDate to, LocalDate checkIn, LocalDate checkOut, int limit, int offset) {
        actor(subject, "ADMIN", "STAFF");
        page(limit, offset);
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        String query = filterText(q);
        if (query != null) {
            String pat = likePattern(query);
            where.append(" AND (LOWER(c.full_name) LIKE ? ESCAPE '\\' OR LOWER(COALESCE(c.phone,'')) LIKE ? ESCAPE '\\' OR LOWER(r.room_number) LIKE ? ESCAPE '\\' OR CAST(b.booking_id AS text) LIKE ? ESCAPE '\\')");
            args.add(pat);
            args.add(pat);
            args.add(pat);
            args.add(pat);
        }
        String statusText = filterText(status);
        if (statusText != null && !"ALL".equals(statusText)) {
            if ("COMPLETED".equals(statusText)) statusText = "CHECKED_OUT";
            if (!Set.of("CONFIRMED", "CHECKED_IN", "CHECKED_OUT", "CANCELLED").contains(statusText)) throw bad();
            where.append(" AND b.booking_status=?");
            args.add(statusText);
        }
        if (customerId != null) {
            where.append(" AND b.customer_id=?");
            args.add(id(customerId));
        }
        if (bookingId != null) {
            where.append(" AND b.booking_id=?");
            args.add(id(bookingId));
        }
        String roomText = filterText(roomNumber);
        if (roomText != null) {
            where.append(" AND LOWER(r.room_number) LIKE ? ESCAPE '\\'");
            args.add(likePattern(roomText));
        }
        if (year != null) {
            if (year < 1900 || year > 2100) throw bad();
            where.append(" AND b.check_in<=? AND b.check_out>=?");
            args.add(LocalDate.of(year, 12, 31));
            args.add(LocalDate.of(year, 1, 1));
        }
        LocalDate f = filterDate(from), t = filterDate(to);
        if (f != null && t != null && t.isBefore(f)) throw bad();
        if (f != null) {
            where.append(" AND b.check_out>=?");
            args.add(f);
        }
        if (t != null) {
            where.append(" AND b.check_in<=?");
            args.add(t);
        }
        LocalDate ci = filterDate(checkIn), co = filterDate(checkOut);
        if (ci != null) {
            where.append(" AND b.check_in=?");
            args.add(ci);
        }
        if (co != null) {
            where.append(" AND b.check_out=?");
            args.add(co);
        }
        args.add(limit);
        args.add(offset);
        return jdbc.query("SELECT " + QUALIFIED_BOOKING_COLUMNS + " FROM bookings b JOIN customers c ON c.customer_id=b.customer_id JOIN rooms r ON r.room_id=b.room_id" + where + " ORDER BY b.booking_id DESC LIMIT ? OFFSET ?", BOOKING, args.toArray());
    }

    public Booking get(String subject, long bookingId) {
        actor(subject, "ADMIN", "STAFF");
        return booking(id(bookingId), false);
    }

    public Booking reserve(String subject, BookingInput in) {
        actor(subject, "ADMIN", "STAFF");
        if (in == null) throw bad();
        long nights = nights(in.checkIn(), in.checkOut());
        int count = guests(in.guestCount());
        long guest = id(in.customerId());
        Room r = room(id(in.roomId()), true);
        roomFits(r, count);
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM bookings WHERE room_id=? AND booking_status='CHECKED_IN' AND check_out<=?)", Boolean.class, r.roomId(), today()))) throw conflict("The guest in this room is due to check out. Complete that check-out first.");
        if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM customers WHERE customer_id=?)", Boolean.class, guest))) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This guest could not be found.");
        try {
            return one(jdbc.query("INSERT INTO bookings(customer_id,room_id,check_in,check_out,guest_count,nightly_rate,total_amount) VALUES (?,?,?,?,?,?,?) RETURNING " + BOOKING_COLUMNS, BOOKING, guest, r.roomId(), in.checkIn(), in.checkOut(), count, r.price(), r.price().multiply(BigDecimal.valueOf(nights))));
        }
        catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, DATES_TAKEN);
            throw ex;
        }
    }

    public Booking modify(String subject, long bookingId, BookingChange in) {
        actor(subject, "ADMIN", "STAFF");
        if (in == null) throw bad();
        long duration = nights(in.checkIn(), in.checkOut());
        int count = guests(in.guestCount());
        Booking b = lockedBooking(id(bookingId));
        editable(b);
        Room r = room(b.roomId(), false);
        roomFits(r, count);
        // Preserve the original confirmed nightly rate, including extensions.
        try {
            return one(jdbc.query("UPDATE bookings SET check_in=?,check_out=?,guest_count=?,total_amount=? WHERE booking_id=? RETURNING " + BOOKING_COLUMNS, BOOKING, in.checkIn(), in.checkOut(), count, b.nightlyRate().multiply(BigDecimal.valueOf(duration)), b.bookingId()));
        }
        catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, DATES_TAKEN);
            throw ex;
        }
    }

    public Booking cancel(String subject, long bookingId) {
        actor(subject, "ADMIN", "STAFF");
        Booking b = lockedBooking(id(bookingId));
        if (!b.bookingStatus().equals("CONFIRMED") || Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM ga_charges WHERE booking_id=?) OR EXISTS(SELECT 1 FROM ga_invoices WHERE booking_id=?) OR COALESCE((SELECT sum(amount) FROM payments WHERE booking_id=?),0)<>COALESCE((SELECT sum(r.amount) FROM ga_refunds r JOIN payments p USING(payment_id) WHERE p.booking_id=?),0)", Boolean.class, b.bookingId(), b.bookingId(), b.bookingId(), b.bookingId()))) throw conflict("Only a confirmed reservation without charges, an invoice or unrefunded payments can be cancelled.");
        return setBookingState(b.bookingId(), "CANCELLED", "");
    }

    /** From the arrival date until the last booked night. A late arrival keeps the booked dates, room and price. */
    public Booking checkIn(String subject, long bookingId) {
        var who = actor(subject, "ADMIN", "STAFF");
        Booking b = lockedBooking(id(bookingId));
        Room r = room(b.roomId(), false);
        if (!b.bookingStatus().equals("CONFIRMED")) throw conflict("Only a confirmed reservation can be checked in.");
        if (today().isBefore(b.checkIn())) throw conflict("Check-in is only possible from the arrival date.");
        if (!today().isBefore(b.checkOut())) throw conflict("The booked stay has already ended. Cancel this reservation and make a new one.");
        if (!r.status().equals("AVAILABLE")) throw conflict("The room is not ready yet. Mark it ready before check-in.");
        try {
            Booking result = setBookingState(b.bookingId(), "CHECKED_IN", ",actual_check_in=now()");
            jdbc.update("UPDATE rooms SET status='OCCUPIED' WHERE room_id=?", b.roomId());
            event(who, today().isAfter(b.checkIn()) ? "LATE_CHECK_IN" : "CHECK_IN", b.bookingId());
            return result;
        }
        catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, "Another guest is already checked in to this room.");
            throw ex;
        }
    }

    /** A guest may leave before the booked date once the early departure has been invoiced in Billing. */
    public Booking checkOut(String subject, long bookingId) {
        var who = actor(subject, "ADMIN", "STAFF");
        Booking b = lockedBooking(id(bookingId));
        Room r = room(b.roomId(), false);
        // New billing-enabled stays require a settled, immutable invoice. Legacy bookings retain prior behavior.
        if (!b.bookingStatus().equals("CHECKED_IN")) throw conflict("Only a checked-in guest can be checked out.");
        boolean early = today().isBefore(b.checkOut());
        if (!r.status().equals("OCCUPIED")) throw conflict("The room is not marked occupied. Refresh and check the room status.");
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT (billing_required OR ?) AND NOT EXISTS(SELECT 1 FROM ga_invoices WHERE booking_id=?) FROM bookings WHERE booking_id=?", Boolean.class, early, b.bookingId(), b.bookingId()))) throw conflict(early ? "This guest is booked until " + b.checkOut() + ". Settle the bill and issue the early departure invoice in Billing first." : "Finalize the settled invoice in Billing before checkout.");
        Booking result = setBookingState(b.bookingId(), "CHECKED_OUT", ",actual_check_out=now()");
        jdbc.update("UPDATE rooms SET status='CLEANING' WHERE room_id=?", b.roomId());
        jdbc.update("INSERT INTO ga_tasks(kind,room_id,description,priority,created_by) SELECT 'HOUSEKEEPING',?,'Checkout cleaning','NORMAL',? WHERE NOT EXISTS(SELECT 1 FROM ga_tasks WHERE room_id=? AND kind='HOUSEKEEPING' AND status<>'COMPLETED')", b.roomId(), Long.parseLong(who.subject().substring(6)), b.roomId());
        event(who, early ? "EARLY_CHECK_OUT" : "CHECK_OUT", b.bookingId());
        return result;
    }
}
