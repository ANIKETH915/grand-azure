package com.grandazure.backend.service.reservation;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.AuthService;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

public final class RoomOperations extends ReservationSupport {
    public RoomOperations(JdbcTemplate jdbc, AuthService auth) {
        super(jdbc, auth);
    }

    private static void validateRoom(RoomInput in) {
        if (in == null || in.roomType() == null || !TYPES.contains(in.roomType()) || in.floor() == null || in.floor()<0 || in.floor()> 200) throw bad("Choose a room type and a floor between 0 and 200.");
        text(in.roomNumber(), 20);
        rate(in.price());
        guests(in.capacity());
    }

    public List<Room> rooms(String subject, int limit, int offset) {
        return rooms(subject, null, limit, offset);
    }

    public List<Room> rooms(String subject, String q, int limit, int offset) {
        actor(subject, "ADMIN", "STAFF");
        page(limit, offset);
        String query = filterText(q);
        if (query == null) {
            return jdbc.query("SELECT " + ROOM_COLUMNS + " FROM rooms ORDER BY room_id LIMIT ? OFFSET ?", ROOM, limit, offset);
        }
        String pat = likePattern(query);
        return jdbc.query("SELECT " + ROOM_COLUMNS + " FROM rooms WHERE LOWER(room_number) LIKE ? ESCAPE '\\' OR LOWER(room_type) LIKE ? ESCAPE '\\' OR CAST(floor AS text) LIKE ? ESCAPE '\\' ORDER BY room_id LIMIT ? OFFSET ?", ROOM, pat, pat, pat, limit, offset);
    }

    public List<Room> available(String subject, LocalDate start, LocalDate end, int count, int limit, int offset) {
        actor(subject, "ADMIN", "STAFF");
        nights(start, end);
        guests(count);
        page(limit, offset);
        return jdbc.query("SELECT " + ROOM_COLUMNS + " FROM rooms r WHERE r.status<>'MAINTENANCE' AND r.capacity>=? AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.room_id=r.room_id AND b.booking_status IN ('CONFIRMED','CHECKED_IN','CHECKED_OUT') AND ((b.check_in<? AND b.room_held_until>?) OR (b.booking_status='CHECKED_IN' AND b.check_out<=?))) ORDER BY price,room_id LIMIT ? OFFSET ?", ROOM, count, end, start, today(), limit, offset);
    }

    public Room createRoom(String subject, RoomInput in) {
        actor(subject, "ADMIN");
        validateRoom(in);
        try {
            return one(jdbc.query("INSERT INTO rooms(room_number,room_type,floor,price,capacity) VALUES (?,?,?,?,?) RETURNING " + ROOM_COLUMNS, ROOM, text(in.roomNumber(), 20), in.roomType(), in.floor(), rate(in.price()), in.capacity()));
        }
        catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, "This room number is already in use.");
            throw ex;
        }
    }

    public Room updateRoom(String subject, long roomId, RoomInput in) {
        actor(subject, "ADMIN");
        validateRoom(in);
        room(id(roomId), true);
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM bookings WHERE room_id=? AND booking_status IN ('CONFIRMED','CHECKED_IN') AND guest_count>?)", Boolean.class, roomId, in.capacity()))) throw conflict("A current or upcoming stay in this room has more guests than this capacity.");
        try {
            return one(jdbc.query("UPDATE rooms SET room_number=?,room_type=?,floor=?,price=?,capacity=? WHERE room_id=? RETURNING " + ROOM_COLUMNS, ROOM, text(in.roomNumber(), 20), in.roomType(), in.floor(), rate(in.price()), in.capacity(), roomId));
        }
        catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, "This room number is already in use.");
            throw ex;
        }
    }

    public Room changeRoomState(String subject, long roomId, RoomState in) {
        var who = actor(subject, "ADMIN", "STAFF");
        Room r = room(id(roomId), true);
        if (in == null || in.status() == null) throw bad();
        String next = in.status();
        if ("STAFF".equals(who.role()) && !(r.status().equals("CLEANING") && next.equals("AVAILABLE"))) throw fail(HttpStatus.FORBIDDEN);
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM bookings WHERE room_id=? AND booking_status='CHECKED_IN')", Boolean.class, roomId))) throw conflict("A guest is staying in this room.");
        if (r.status().equals("OCCUPIED")) throw conflict("An occupied room changes only through check-out.");
        if (!Set.of("AVAILABLE", "MAINTENANCE", "CLEANING").contains(next)) throw conflict("Choose a valid room status.");
        if (next.equals("AVAILABLE") && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM ga_tasks WHERE room_id=? AND kind='MAINTENANCE' AND status<>'COMPLETED')", Boolean.class, roomId))) throw conflict("Finish the open repair for this room first.");
        if (next.equals("MAINTENANCE") && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM bookings WHERE room_id=? AND booking_status IN ('CONFIRMED','CHECKED_IN'))", Boolean.class, roomId))) throw conflict("This room has upcoming reservations, so it cannot be put out of use.");
        Room updated = one(jdbc.query("UPDATE rooms SET status=? WHERE room_id=? RETURNING " + ROOM_COLUMNS, ROOM, next, roomId));
        if (next.equals("AVAILABLE") && r.status().equals("CLEANING")) {
            jdbc.update("UPDATE ga_tasks SET status='COMPLETED',completed_at=now() WHERE room_id=? AND kind='HOUSEKEEPING' AND status<>'COMPLETED'", roomId);
            jdbc.update("INSERT INTO staff_audit(actor_id,action,target_kind,target_id) VALUES (?,'ROOM_READY','ROOM',?)", Long.parseLong(who.subject().substring(6)), roomId);
        }
        return updated;
    }
}
