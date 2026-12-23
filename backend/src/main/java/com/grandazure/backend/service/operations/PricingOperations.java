package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import static java.math.RoundingMode.HALF_UP;

final class PricingOperations extends OperationsSupport {
    PricingOperations(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
    }

    List<Map<String, Object>> pricing(Map<String, String> p, int limit, int offset) {
        LocalDate day = date(p, "date");
        if (day.isBefore(today()) || day.isAfter(today().plusYears(2))) throw bad("Invalid pricing date");
        var rows = db.queryForList("SELECT r.room_id,r.room_number,r.room_type,r.price, (SELECT count(*) FROM rooms x WHERE x.room_type=r.room_type AND x.status<>'MAINTENANCE') AS inventory, (SELECT count(DISTINCT b.room_id) FROM bookings b JOIN rooms x USING(room_id) WHERE x.room_type=r.room_type AND x.status<>'MAINTENANCE' AND b.booking_status IN ('CONFIRMED','CHECKED_IN') AND b.check_in<=? AND b.check_out>?) AS booked FROM rooms r WHERE status<>'MAINTENANCE' ORDER BY r.room_id LIMIT ? OFFSET ?", day, day, limit, offset);
        // The newest active rule for each room type, read once instead of once per room.
        var rules = new HashMap<Object, Map<String, Object>>();
        for (var rule : db.queryForList("SELECT DISTINCT ON (room_type) * FROM ga_pricing_rules WHERE active AND start_date<=? AND end_date>=? ORDER BY room_type,id DESC", day, day)) rules.put(rule.get("room_type"), rule);
        var result = new ArrayList<Map<String, Object>>();
        for (var row : rows) {
            var r = new LinkedHashMap<>(row);
            BigDecimal occ = num(r, "inventory").signum() == 0 ? ZERO : num(r, "booked").multiply(HUNDRED).divide(num(r, "inventory"), 2, HALF_UP);
            int adj = occ.compareTo(new BigDecimal("90")) >= 0 ? 35 : occ.compareTo(new BigDecimal("75")) >= 0 ? 20 : occ.compareTo(new BigDecimal("30"))<0 ? -10 : 0;
            if (day.getDayOfWeek() == DayOfWeek.FRIDAY || day.getDayOfWeek() == DayOfWeek.SATURDAY) adj += 10;
            var rule = rules.get(r.get("room_type"));
            BigDecimal adjustment = BigDecimal.valueOf(adj), base = num(r, "price");
            if (rule != null) adjustment = adjustment.add(num(rule, "adjustment"));
            BigDecimal recommended = base.multiply(HUNDRED.add(adjustment)).divide(HUNDRED, 2, HALF_UP).max(new BigDecimal("0.01")).min(new BigDecimal("9999999999.99"));
            if (rule != null) recommended = recommended.max(num(rule, "min_rate")).min(num(rule, "max_rate"));
            r.put("occupancy_pct", occ);
            r.put("adjustment_pct", adjustment);
            r.put("recommended", recommended);
            r.put("date", day);
            result.add(r);
        }
        return result;
    }

    List<Map<String, Object>> rules(int limit, int offset) {
        return db.queryForList("SELECT * FROM ga_pricing_rules ORDER BY id DESC LIMIT ? OFFSET ?", limit, offset);
    }

    void ruleSave(Map<String, String> p, long actor) {
        String type = choice(p, "type", TYPES);
        LocalDate from = date(p, "from"), to = date(p, "to");
        if (to.isBefore(from)) throw bad("Invalid date range");
        BigDecimal min = positive(p, "min"), max = positive(p, "max"), adj = decimal(p, "adjustment", new BigDecimal("-50"), HUNDRED);
        if (min.compareTo(max)> 0) throw bad("Min exceeds max");
        boolean active = choice(p, "active", Set.of("true", "false")).equals("true");
        long id;
        if (optional(p, "id", 20).isEmpty()) id = db.queryForObject("INSERT INTO ga_pricing_rules(room_type,start_date,end_date,min_rate,max_rate,adjustment,active) VALUES (?,?,?,?,?,?,?) RETURNING id", Long.class, type, from, to, min, max, adj, active);
        else {
            id = id(p, "id");
            if (db.update("UPDATE ga_pricing_rules SET room_type=?,start_date=?,end_date=?,min_rate=?,max_rate=?,adjustment=?,active=? WHERE id=?", type, from, to, min, max, adj, active, id) != 1) throw error(HttpStatus.NOT_FOUND, "Rule not found");
        }
        event(actor, "PRICING_RULE_SAVED", "RULE", id);
    }

    void priceApply(Map<String, String> p, long actor) {
        long id = id(p, "roomId");
        BigDecimal expected = positive(p, "expectedBase"), rate = positive(p, "rate");
        if (db.update("UPDATE rooms SET price=? WHERE room_id=? AND price=? AND status<>'MAINTENANCE'", rate, id, expected) != 1) throw conflict("Room rate changed; refresh before approval");
        event(actor, "ROOM_RATE_UPDATED", "ROOM", id);
    }
}
