package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static java.math.RoundingMode.HALF_UP;

final class ReportingOperations extends OperationsSupport {
    private final BillingOperations billing;

    ReportingOperations(JdbcTemplate db, AuthService auth, ReservationService reservations, BillingOperations billing) {
        super(db, auth, reservations);
        this.billing = billing;
    }

    List<Map<String, Object>> analytics(Map<String, String> p) {
        LocalDate from = date(p, "from"), to = date(p, "to");
        if (to.isBefore(from) || to.isAfter(from.plusDays(366))) throw bad("Invalid report range");
        BigDecimal collected = sum("SELECT COALESCE(sum(amount),0) FROM payments WHERE " + PAYMENT_DAY + " BETWEEN ? AND ?", from, to), refunded = sum("SELECT COALESCE(sum(amount),0) FROM ga_refunds WHERE " + REFUND_DAY + " BETWEEN ? AND ?", from, to), billed = sum("SELECT COALESCE(sum(total),0) FROM ga_invoices WHERE " + INVOICE_DAY + " BETWEEN ? AND ?", from, to);
        var result = new ArrayList<Map<String, Object>>();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("from", from);
        summary.put("to", to);
        summary.put("invoice_total", billed);
        summary.put("collections", collected);
        summary.put("refunds", refunded);
        summary.put("net_collections", collected.subtract(refunded));
        long openCount = db.queryForObject("SELECT count(*) FROM ga_folios f JOIN bookings b USING(booking_id) WHERE b.booking_status IN ('CONFIRMED','CHECKED_IN') AND NOT EXISTS(SELECT 1 FROM ga_invoices i WHERE i.booking_id=b.booking_id)", Long.class);
        summary.put("open_folios", openCount);
        if (openCount <= 500) {
            BigDecimal outstanding = ZERO;
            for (var row : db.queryForList("SELECT b.booking_id FROM ga_folios f JOIN bookings b USING(booking_id) WHERE b.booking_status IN ('CONFIRMED','CHECKED_IN') AND NOT EXISTS(SELECT 1 FROM ga_invoices i WHERE i.booking_id=b.booking_id)")) {
                long id = ((Number) row.get("booking_id")).longValue();
                outstanding = outstanding.add(billing.calculate(id, billing.booking(id, false)).due().max(ZERO));
            }
            summary.put("open_folio_balance", outstanding);
        } else summary.put("balance_scope", "More than 500 open folios; balance not aggregated");
        LocalDate exclusive = to.plusDays(1);
        Map<String, Object> stay = one("SELECT COALESCE(sum(GREATEST(0,LEAST(check_out,?)-GREATEST(check_in,?))),0) AS nights,COALESCE(sum(nightly_rate*GREATEST(0,LEAST(check_out,?)-GREATEST(check_in,?))),0) AS room_value FROM bookings WHERE booking_status IN ('CHECKED_IN','CHECKED_OUT') AND check_in<? AND check_out>?", exclusive, from, exclusive, from, exclusive, from);
        BigDecimal occupied = num(stay, "nights"), roomValue = num(stay, "room_value");
        summary.put("recorded_stay_nights", occupied);
        if (occupied.signum()> 0) summary.put("room_rate_per_stay_night", roomValue.divide(occupied, 2, HALF_UP));
        summary.put("current_occupied_rooms", db.queryForObject("SELECT count(*) FROM rooms WHERE status='OCCUPIED'", Long.class));
        summary.put("current_rooms", db.queryForObject("SELECT count(*) FROM rooms", Long.class));
        result.add(summary);
        result.addAll(db.queryForList("SELECT payment_method,sum(amount) AS collected FROM payments WHERE " + PAYMENT_DAY + " BETWEEN ? AND ? GROUP BY payment_method ORDER BY payment_method", from, to));
        result.addAll(db.queryForList("SELECT day::date AS day,COALESCE((SELECT sum(total) FROM ga_invoices WHERE " + INVOICE_DAY + "=day::date),0) AS invoice_total,COALESCE((SELECT sum(amount) FROM payments WHERE " + PAYMENT_DAY + "=day::date),0) AS collections FROM generate_series(CAST(? AS date),CAST(? AS date),interval '1 day') AS days(day) ORDER BY day", from, to));
        return result;
    }

    List<Map<String, Object>> closing(int limit, int offset) {
        var out = new ArrayList<Map<String, Object>>();
        out.addAll(analytics(Map.of("from", today().toString(), "to", today().toString())));
        out.addAll(db.queryForList("SELECT * FROM ga_closings ORDER BY business_date DESC LIMIT ? OFFSET ?", limit, offset));
        return out;
    }

    List<Map<String, Object>> audit(int limit, int offset) {
        return db.queryForList("SELECT a.audit_id,a.occurred_at,s.full_name AS actor,a.action,a.target_kind,a.target_id FROM staff_audit a LEFT JOIN staff_accounts s ON s.staff_id=a.actor_id ORDER BY a.audit_id DESC LIMIT ? OFFSET ?", limit, offset);
    }

    void closeDay(Map<String, String> p, long actor) {
        financialLock();
        BigDecimal received = sum("SELECT COALESCE(sum(amount),0) FROM payments WHERE " + PAYMENT_DAY + "=?", today()), refunded = sum("SELECT COALESCE(sum(amount),0) FROM ga_refunds WHERE " + REFUND_DAY + "=?", today()), counted = decimal(p, "counted", new BigDecimal("-9999999999.99"), new BigDecimal("9999999999.99")), billed = sum("SELECT COALESCE(sum(total),0) FROM ga_invoices WHERE " + INVOICE_DAY + "=?", today());
        if (received.subtract(refunded).compareTo(counted) != 0) throw conflict("Counted net payments do not reconcile");
        db.update("INSERT INTO ga_closings(business_date,collected,refunded,counted,invoice_total,notes,actor_id) VALUES (?,?,?,?,?,?,?)", today(), received, refunded, counted, billed, text(p, "notes", 240), actor);
        event(actor, "FINANCIAL_DAY_CLOSED", "CLOSING", today().toEpochDay());
    }
}
