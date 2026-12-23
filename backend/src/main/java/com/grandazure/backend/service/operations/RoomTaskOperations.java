package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

final class RoomTaskOperations extends OperationsSupport {
    RoomTaskOperations(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
    }

    List<Map<String, Object>> tasks(Map<String, String> p, int limit, int offset) {
        return db.queryForList("SELECT t.id,t.kind,r.room_number,t.description,t.priority,t.status,t.assignee,t.created_at,t.completed_at FROM ga_tasks t JOIN rooms r USING(room_id) WHERE t.kind=? ORDER BY t.id DESC LIMIT ? OFFSET ?", choice(p, "kind", KINDS), limit, offset);
    }

    List<Map<String, Object>> floor(Map<String, String> p, int limit, int offset) {
        return db.queryForList("SELECT room_id,room_number,room_type,floor,capacity,price,status FROM rooms WHERE floor=? ORDER BY room_number LIMIT ? OFFSET ?", integer(p, "floor", 0, 200), limit, offset);
    }

    List<Map<String, Object>> calendar(Map<String, String> p, int limit, int offset) {
        LocalDate start = date(p, "from"), end = date(p, "to");
        if (!end.isAfter(start) || end.isAfter(start.plusDays(31))) throw bad("Calendar range 1–31 days");
        return db.queryForList("SELECT b.booking_id,r.room_number,c.full_name AS guest,b.check_in,b.check_out,b.room_held_until,b.booking_status FROM bookings b JOIN rooms r USING(room_id) JOIN customers c USING(customer_id) WHERE b.check_in<? AND GREATEST(b.room_held_until,b.check_in+1)>? AND b.booking_status<>'CANCELLED' ORDER BY r.room_number,b.check_in LIMIT ? OFFSET ?", end, start, limit, offset);
    }

    void taskCreate(Map<String, String> p, long actor) {
        long room = id(p, "roomId");
        String kind = choice(p, "kind", KINDS);
        one("SELECT room_id FROM rooms WHERE room_id=? FOR UPDATE", room);
        long id = db.queryForObject("INSERT INTO ga_tasks(kind,room_id,description,priority,assignee,created_by) VALUES (?,?,?,?,?,?) RETURNING id", Long.class, kind, room, text(p, "description", 240), choice(p, "priority", Set.of("NORMAL", "HIGH", "URGENT")), optional(p, "assignee", 120), actor);
        event(actor, "TASK_CREATED", "TASK", id);
    }

    void taskUpdate(Map<String, String> p, long actor) {
        long id = id(p, "id");
        var task = one("SELECT * FROM ga_tasks WHERE id=? FOR UPDATE", id);
        String state = choice(p, "status", Set.of("IN_PROGRESS", "COMPLETED"));
        if ("COMPLETED".equals(task.get("status"))) throw conflict("Task is already complete");
        if ("COMPLETED".equals(state) && !"IN_PROGRESS".equals(task.get("status"))) throw conflict("Start task before completing it");
        db.update("UPDATE ga_tasks SET status=?,assignee=?,completed_at=CASE WHEN ?='COMPLETED' THEN now() ELSE NULL END WHERE id=?", state, optional(p, "assignee", 120), state, id);
        event(actor, "TASK_UPDATED", "TASK", id);
    }

    void roomReady(String subject, Map<String, String> p) {
        long id = id(p, "roomId");
        var r = one("SELECT status FROM rooms WHERE room_id=? FOR UPDATE", id);
        if (!"CLEANING".equals(r.get("status"))) throw conflict("Room must be awaiting cleaning");
        reservations.changeRoomState(subject, id, new com.grandazure.backend.dto.ReservationData.RoomState("AVAILABLE"));
    }

    void roomHold(String subject, String action, Map<String, String> p, long actor) {
        long id = id(p, "roomId");
        reservations.changeRoomState(subject, id, new com.grandazure.backend.dto.ReservationData.RoomState(action.equals("room-hold") ? "MAINTENANCE" : "CLEANING"));
        event(actor, action.equals("room-hold") ? "MAINTENANCE_HOLD" : "MAINTENANCE_RELEASED", "ROOM", id);
    }
}
