package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static java.math.RoundingMode.HALF_UP;

abstract class OperationsSupport {
    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    static final BigDecimal ZERO = new BigDecimal("0.00"), HUNDRED = new BigDecimal("100");
    static final Set<String> TYPES = Set.of("STANDARD", "DELUXE", "SUITE", "LUXURY_SUITE", "PRESIDENTIAL_SUITE");
    static final Set<String> METHODS = Set.of("CASH", "UPI", "CREDIT_CARD", "DEBIT_CARD", "NET_BANKING");
    static final Set<String> KINDS = Set.of("HOUSEKEEPING", "MAINTENANCE", "GUEST_REQUEST");
    final JdbcTemplate db;
    final AuthService auth;
    final ReservationService reservations;

    OperationsSupport(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        this.db = db;
        this.auth = auth;
        this.reservations = reservations;
    }

    static ResponseStatusException error(HttpStatus s, String m) {
        return new ResponseStatusException(s, m);
    }

    static ResponseStatusException bad(String m) {
        return error(HttpStatus.BAD_REQUEST, m);
    }

    static ResponseStatusException conflict(String m) {
        return error(HttpStatus.CONFLICT, m);
    }

    AuthService.Identity actor(String subject, boolean admin) {
        var a = auth.identity(subject);
        if (a.mustChangePassword() || !(admin ? "ADMIN".equals(a.role()) : Set.of("ADMIN", "STAFF").contains(a.role()))) throw error(HttpStatus.FORBIDDEN, "Access denied");
        return a;
    }

    static long actorId(AuthService.Identity a) {
        return Long.parseLong(a.subject().substring(6));
    }

    void event(long a, String action, String kind, long id) {
        db.update("INSERT INTO staff_audit(actor_id,action,target_kind,target_id) VALUES (?,?,?,?)", a, action, kind, id);
    }

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    static String text(Map<String, String> p, String key, int max) {
        String v = p.get(key);
        if (v == null || v.isBlank() || v.length()> max || v.codePoints().anyMatch(Character::isISOControl)) throw bad("Invalid " + key);
        return v.strip();
    }

    static String optional(Map<String, String> p, String key, int max) {
        return p.get(key) == null || p.get(key).isBlank() ? "" : text(p, key, max);
    }

    static long id(Map<String, String> p, String k) {
        try {
            long n = Long.parseLong(p.get(k));
            if (n> 0) return n;
        } catch (Exception ignored) {}
        throw bad("Select a valid " + k);
    }

    static int integer(Map<String, String> p, String k, int min, int max) {
        try {
            int n = Integer.parseInt(p.get(k));
            if (n >= min && n <= max) return n;
        } catch (Exception ignored) {}
        throw bad("Invalid " + k);
    }

    static BigDecimal decimal(Map<String, String> p, String k, BigDecimal min, BigDecimal max) {
        try {
            String v = p.get(k);
            if (v == null || !v.matches("-?[0-9]{1,12}(\\.[0-9]{1,2})?")) throw new IllegalArgumentException();
            BigDecimal n = new BigDecimal(v);
            if (n.compareTo(min) >= 0 && n.compareTo(max) <= 0) return n.setScale(2, HALF_UP);
        } catch (Exception ignored) {}
        throw bad("Invalid " + k);
    }

    static BigDecimal amount(Map<String, String> p, String k) {
        return decimal(p, k, ZERO, new BigDecimal("9999999999.99"));
    }

    static BigDecimal positive(Map<String, String> p, String k) {
        BigDecimal n = amount(p, k);
        if (n.signum() == 0) throw bad("Amount must be positive");
        return n;
    }

    static BigDecimal tax(Map<String, String> p, String k) {
        return decimal(p, k, ZERO, HUNDRED);
    }

    static LocalDate date(Map<String, String> p, String k) {
        try {
            LocalDate d = LocalDate.parse(p.get(k));
            if (d.getYear() >= 2000 && d.getYear() <= 2100) return d;
        } catch (Exception ignored) {}
        throw bad("Invalid " + k);
    }

    static LocalDate historyDate(Map<String, String> p, String k) {
        try {
            LocalDate d = LocalDate.parse(p.get(k));
            if (d.getYear() >= 1900 && d.getYear() <= 2100) return d;
        } catch (Exception ignored) {}
        throw bad("Invalid " + k);
    }

    static String likePattern(String raw) {
        String escaped = raw.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    static String choice(Map<String, String> p, String k, Set<String> allowed) {
        String v = text(p, k, 40);
        if (!allowed.contains(v)) throw bad("Invalid " + k);
        return v;
    }

    static UUID requestId(Map<String, String> p) {
        try {
            return UUID.fromString(p.get("requestId"));
        } catch (Exception ex) {
            throw bad("Valid request ID required");
        }
    }

    static BigDecimal num(Map<String, Object> r, String k) {
        return new BigDecimal(r.get(k).toString());
    }

    Map<String, Object> one(String sql, Object... args) {
        var list = db.queryForList(sql, args);
        if (list.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Record not found");
        return list.get(0);
    }

    BigDecimal sum(String sql, Object...args) {
        BigDecimal n = db.queryForObject(sql, BigDecimal.class, args);
        return n == null ? ZERO : n;
    }

    boolean exists(String sql, Object...args) {
        return Boolean.TRUE.equals(db.queryForObject(sql, Boolean.class, args));
    }

    String setting(String key) {
        var list = db.queryForList("SELECT setting_value FROM app_settings WHERE setting_key=?", String.class, key);
        return list.isEmpty() ? "" : list.get(0);
    }

    void putSetting(String k, String v) {
        db.update("INSERT INTO app_settings(setting_key,setting_value) VALUES (?,?) ON CONFLICT(setting_key) DO UPDATE SET setting_value=excluded.setting_value", k, v);
    }

    BigDecimal roomTax() {
        String s = setting("room_tax_pct");
        if (s.isEmpty()) throw conflict("Admin must configure room tax before opening billing");
        return new BigDecimal(s);
    }

    /**
     * One money change at a time in a hotel, so a day cannot be closed while a payment is being written.
     * Every hotel has its own closings table and so its own lock; "public" keeps the number it always had.
     */
    void financialLock() {
        db.query("SELECT pg_advisory_xact_lock(CASE WHEN 'ga_closings'::regclass='public.ga_closings'::regclass THEN 817203441 ELSE 817203441::bigint*4294967296+'ga_closings'::regclass::oid::bigint END)", r -> {});
    }

    /**
     * The hotel day that new payments, refunds and invoices count towards: today or, once today has
     * been closed, the next day. A closed day therefore never changes. Take financialLock() first.
     */
    LocalDate businessDay() {
        LocalDate closed = db.queryForObject("SELECT max(business_date) FROM ga_closings", LocalDate.class);
        return closed == null || closed.isBefore(today()) ? today() : closed.plusDays(1);
    }

    // Records from before business days were stored count towards their calendar day in India.
    static final String PAYMENT_DAY = "COALESCE(business_date,(payment_date AT TIME ZONE 'Asia/Kolkata')::date)";

    static final String REFUND_DAY = "COALESCE(business_date,(created_at AT TIME ZONE 'Asia/Kolkata')::date)";

    static final String INVOICE_DAY = "COALESCE(business_date,(issued_at AT TIME ZONE 'Asia/Kolkata')::date)";
}
