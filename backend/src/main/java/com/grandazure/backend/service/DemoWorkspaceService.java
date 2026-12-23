package com.grandazure.backend.service;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.operations.OperationsEngine;
import com.grandazure.backend.service.reservation.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Centralized demo workspace execution boundary delegating to existing hotel domain services. */
@Service
@Profile("postgres")
public class DemoWorkspaceService {
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Asia/Kolkata");
    public static final String SAMPLE_RECORD_LABEL = "Sample record \u2014 added for viewing purposes.";
    private final DemoSessions demos;
    private final JdbcTemplate jdbc;
    private final AuthService auth;
    private final RoomOperations roomOperations;
    private final GuestOperations guestOperations;
    private final BookingOperations bookingOperations;
    private final OperationsEngine operationsEngine;
    private final StaffService staff;

    public record SampleRecords(
            String label,
            List<Long> rooms,
            List<Long> guests,
            List<Long> bookings,
            List<Long> folios,
            List<Long> payments,
            List<Long> invoices,
            List<Long> services) {}

    public record DashboardSummary(
            long totalRooms,
            long availableRooms,
            long occupiedRooms,
            long cleaningRooms,
            long maintenanceRooms,
            long occupancyPct,
            long totalGuests,
            long totalBookings,
            long confirmedBookings,
            long inHouseCount,
            long arrivalsToday,
            long departuresDue,
            long completedStays,
            long cancelledStays,
            int reservationLimit,
            BigDecimal todayCollections,
            BigDecimal todayRefunds,
            long openFolios,
            List<StaffService.Audit> recentAudit) {}

    public DemoWorkspaceService(DemoSessions demos, JdbcTemplate jdbc, AuthService auth, ReservationService reservations, StaffService staff) {
        this.staff = staff;
        this.demos = demos;
        this.jdbc = jdbc;
        this.auth = auth;
        this.roomOperations = new RoomOperations(jdbc, auth);
        this.guestOperations = new GuestOperations(jdbc, auth);
        this.bookingOperations = new BookingOperations(jdbc, auth);
        this.operationsEngine = new OperationsEngine(jdbc, auth, reservations);
    }

    private <T> T execute(Jwt jwt, Function<String, T> work) {
        try {
            return demos.withWorkspace(jwt, work);
        } catch (DataIntegrityViolationException ex) {
            for (Throwable t = ex; t != null; t = t.getCause()) {
                if (t instanceof SQLException sql && "23514".equals(sql.getSQLState())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Demo workspace record limit reached.");
                }
            }
            throw ex;
        }
    }

    public AuthService.Identity identity(Jwt jwt) {
        return execute(jwt, auth::identity);
    }

    public SampleRecords samples(Jwt jwt) {
        return execute(jwt, actor -> {
            var who = auth.identity(actor);
            if (!Set.of("ADMIN", "STAFF").contains(who.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            UUID workspaceId = UUID.fromString(jwt.getSubject().substring(5));
            var byType = new HashMap<String, List<Long>>();
            jdbc.query(
                    "SELECT entity_type, record_id FROM grandazure_demo.sample_records WHERE workspace_id=? ORDER BY entity_type, record_id",
                    rs -> {
                        byType.computeIfAbsent(rs.getString(1), ignored -> new ArrayList<>()).add(rs.getLong(2));
                    },
                    workspaceId);
            return new SampleRecords(
                    SAMPLE_RECORD_LABEL,
                    List.copyOf(byType.getOrDefault("ROOM", List.of())),
                    List.copyOf(byType.getOrDefault("GUEST", List.of())),
                    List.copyOf(byType.getOrDefault("BOOKING", List.of())),
                    List.copyOf(byType.getOrDefault("FOLIO", List.of())),
                    List.copyOf(byType.getOrDefault("PAYMENT", List.of())),
                    List.copyOf(byType.getOrDefault("INVOICE", List.of())),
                    List.copyOf(byType.getOrDefault("SERVICE", List.of())));
        });
    }

    public Map<String, String> access(Jwt jwt, String area) {
        return execute(jwt, actor -> {
            var who = auth.identity(actor);
            if ("admin".equals(area) || "finance".equals(area)) {
                if (!"ADMIN".equals(who.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            } else if ("reception".equals(area) || "housekeeping".equals(area)) {
                if (!Set.of("ADMIN", "STAFF").contains(who.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            } else {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
            return Map.of("area", area, "access", "GRANTED");
        });
    }

    public DashboardSummary dashboard(Jwt jwt) {
        return execute(jwt, actor -> {
            var who = auth.identity(actor);
            if (!Set.of("ADMIN", "STAFF").contains(who.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            LocalDate today = LocalDate.now(HOTEL_ZONE);
            long totalRooms = count("SELECT count(*) FROM rooms");
            long availableRooms = count("SELECT count(*) FROM rooms WHERE status='AVAILABLE'");
            long occupiedRooms = count("SELECT count(*) FROM rooms WHERE status='OCCUPIED'");
            long cleaningRooms = count("SELECT count(*) FROM rooms WHERE status='CLEANING'");
            long maintenanceRooms = count("SELECT count(*) FROM rooms WHERE status='MAINTENANCE'");
            long occupancyPct = totalRooms == 0 ? 0L : Math.round(100.0 * occupiedRooms / totalRooms);
            long totalGuests = count("SELECT count(*) FROM customers");
            long totalBookings = count("SELECT count(*) FROM bookings");
            long confirmedBookings = count("SELECT count(*) FROM bookings WHERE booking_status='CONFIRMED'");
            long inHouseCount = count("SELECT count(*) FROM bookings WHERE booking_status='CHECKED_IN'");
            long arrivalsToday = count("SELECT count(*) FROM bookings WHERE booking_status='CONFIRMED' AND check_in=?", today);
            long departuresDue = count("SELECT count(*) FROM bookings WHERE booking_status='CHECKED_IN' AND check_out<=?", today);
            long completedStays = count("SELECT count(*) FROM bookings WHERE booking_status='CHECKED_OUT'");
            long cancelledStays = count("SELECT count(*) FROM bookings WHERE booking_status='CANCELLED'");
            BigDecimal todayCollections = amount("SELECT COALESCE(sum(amount),0) FROM payments WHERE COALESCE(business_date,(payment_date AT TIME ZONE 'Asia/Kolkata')::date)=?", today);
            BigDecimal todayRefunds = amount("SELECT COALESCE(sum(amount),0) FROM ga_refunds WHERE COALESCE(business_date,(created_at AT TIME ZONE 'Asia/Kolkata')::date)=?", today);
            long openFolios = count("SELECT count(*) FROM ga_folios f JOIN bookings b USING(booking_id) WHERE b.booking_status IN ('CONFIRMED','CHECKED_IN') AND NOT EXISTS(SELECT 1 FROM ga_invoices i WHERE i.booking_id=b.booking_id)");
            List<StaffService.Audit> recentAudit = "ADMIN".equals(who.role()) ? queryAudit(8, 0) : List.of();
            return new DashboardSummary(
                    totalRooms, availableRooms, occupiedRooms, cleaningRooms, maintenanceRooms, occupancyPct,
                    totalGuests, totalBookings, confirmedBookings, inHouseCount, arrivalsToday, departuresDue,
                    completedStays, cancelledStays, 100, todayCollections, todayRefunds, openFolios, recentAudit);
        });
    }

    public List<StaffService.Audit> audit(Jwt jwt, int limit, int offset) {
        if (limit < 1 || limit > 100 || offset < 0 || offset > 10_000_000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return execute(jwt, actor -> {
            var who = auth.identity(actor);
            if (!"ADMIN".equals(who.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            return queryAudit(limit, offset);
        });
    }

    // Accounts made in a demo stay in that demo. Nobody can sign in with them: they have no hotel ID.
    public List<StaffService.Staff> staff(Jwt jwt, String q, Boolean active, int limit, int offset) {
        return execute(jwt, actor -> staff.list(actor, q, active, limit, offset));
    }

    public StaffService.Staff createStaff(Jwt jwt, StaffService.Create in) {
        return execute(jwt, actor -> staff.create(actor, in));
    }

    public StaffService.Staff editStaff(Jwt jwt, long id, StaffService.Edit in) {
        return execute(jwt, actor -> staff.edit(actor, id, in));
    }

    public StaffService.Staff staffActive(Jwt jwt, long id, StaffService.Active in) {
        return execute(jwt, actor -> staff.active(actor, id, in));
    }

    public StaffService.Staff resetStaff(Jwt jwt, long id, StaffService.Reset in) {
        return execute(jwt, actor -> staff.reset(actor, id, in));
    }

    public List<Room> rooms(Jwt jwt, String q, int limit, int offset) {
        return execute(jwt, actor -> roomOperations.rooms(actor, q, limit, offset));
    }

    public List<Room> available(Jwt jwt, LocalDate start, LocalDate end, int guests, int limit, int offset) {
        return execute(jwt, actor -> roomOperations.available(actor, start, end, guests, limit, offset));
    }

    public Room createRoom(Jwt jwt, RoomInput in) {
        return execute(jwt, actor -> roomOperations.createRoom(actor, in));
    }

    public Room updateRoom(Jwt jwt, long id, RoomInput in) {
        return execute(jwt, actor -> roomOperations.updateRoom(actor, id, in));
    }

    public Room changeRoomState(Jwt jwt, long id, RoomState in) {
        return execute(jwt, actor -> roomOperations.changeRoomState(actor, id, in));
    }

    public List<Guest> guests(Jwt jwt, String q, int limit, int offset) {
        return execute(jwt, actor -> guestOperations.guests(actor, q, limit, offset));
    }

    public Guest createGuest(Jwt jwt, GuestInput in) {
        return execute(jwt, actor -> guestOperations.createGuest(actor, in));
    }

    public Guest updateGuest(Jwt jwt, long id, GuestInput in) {
        return execute(jwt, actor -> guestOperations.updateGuest(actor, id, in));
    }

    public List<Booking> bookings(Jwt jwt, String q, String status, Long customerId, Long bookingId, String roomNumber, Integer year,
            LocalDate from, LocalDate to, LocalDate checkIn, LocalDate checkOut, int limit, int offset) {
        return execute(jwt, actor -> bookingOperations.bookings(actor, q, status, customerId, bookingId, roomNumber, year, from, to, checkIn, checkOut, limit, offset));
    }

    public Booking booking(Jwt jwt, long id) {
        return execute(jwt, actor -> bookingOperations.get(actor, id));
    }

    public Booking reserve(Jwt jwt, BookingInput in) {
        return execute(jwt, actor -> bookingOperations.reserve(actor, in));
    }

    public Booking modifyBooking(Jwt jwt, long id, BookingChange in) {
        return execute(jwt, actor -> bookingOperations.modify(actor, id, in));
    }

    public Booking cancelBooking(Jwt jwt, long id) {
        return execute(jwt, actor -> bookingOperations.cancel(actor, id));
    }

    public Booking checkIn(Jwt jwt, long id) {
        return execute(jwt, actor -> bookingOperations.checkIn(actor, id));
    }

    public Booking checkOut(Jwt jwt, long id) {
        return execute(jwt, actor -> bookingOperations.checkOut(actor, id));
    }

    public List<Map<String, Object>> operationsRead(Jwt jwt, String view, Map<String, String> params) {
        return execute(jwt, actor -> operationsEngine.read(actor, view, params));
    }

    public Map<String, Object> operationsWrite(Jwt jwt, String action, Map<String, String> params) {
        return execute(jwt, actor -> operationsEngine.write(actor, action, params));
    }

    public Map<String, Object> invoicePdf(Jwt jwt, long bookingId) {
        return execute(jwt, actor -> operationsEngine.invoicePdf(actor, bookingId));
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0L : n;
    }

    private BigDecimal amount(String sql, Object... args) {
        BigDecimal n = jdbc.queryForObject(sql, BigDecimal.class, args);
        return n == null ? new BigDecimal("0.00") : n;
    }

    private List<StaffService.Audit> queryAudit(int limit, int offset) {
        return jdbc.query(
                "SELECT audit_id,actor_id,action,target_kind,target_id,occurred_at FROM staff_audit ORDER BY audit_id DESC LIMIT ? OFFSET ?",
                (r, i) -> new StaffService.Audit(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4), r.getLong(5), r.getTimestamp(6).toInstant().toString()),
                limit, offset);
    }
}
