package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

final class AllocationOperations extends OperationsSupport {
    AllocationOperations(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
    }

    List<Map<String, Object>> allocation(Map<String, String> p, int limit, int offset) {
        LocalDate in = date(p, "from"), out = date(p, "to");
        if (in.isBefore(today()) || !out.isAfter(in) || out.isAfter(in.plusDays(30)) || in.isAfter(today().plusYears(2))) throw bad("Invalid stay dates");
        int count = integer(p, "guests", 1, 20), floor = integer(p, "floor", -1, 200);
        BigDecimal budget = positive(p, "budget");
        String type = choice(p, "type", Set.of("ANY", "STANDARD", "DELUXE", "SUITE", "LUXURY_SUITE", "PRESIDENTIAL_SUITE"));
        return db.queryForList("SELECT r.room_id,r.room_number,r.room_type,r.floor,r.capacity,r.price,r.status,r.price*? AS stay_total, (50 + CASE WHEN r.status='AVAILABLE' THEN 20 ELSE 0 END + CASE WHEN ?=-1 OR r.floor=? THEN 15 ELSE 0 END + CASE WHEN ?='ANY' OR r.room_type=? THEN 15 ELSE 0 END) AS score FROM rooms r WHERE r.capacity>=? AND r.price<=? AND r.status<>'MAINTENANCE' AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.room_id=r.room_id AND b.booking_status IN ('CONFIRMED','CHECKED_IN','CHECKED_OUT') AND ((b.check_in<? AND b.room_held_until>?) OR (b.booking_status='CHECKED_IN' AND b.check_out<=?))) ORDER BY score DESC,price,room_id LIMIT ? OFFSET ?", ChronoUnit.DAYS.between(in, out), floor, floor, type, type, count, budget, out, in, today(), limit, offset);
    }
}
