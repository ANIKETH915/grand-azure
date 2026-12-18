package com.grandazure.backend.service;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service @Profile("postgres")
public class StaffService {
    public record Staff(long staffId, String username, String fullName, String email, String phone, String role, boolean active, boolean mustChangePassword, String createdAt) {}
    public record Create(String username, String fullName, String email, String phone, String temporaryPassword) {}
    public record Edit(String fullName, String email, String phone) {}
    public record Active(Boolean active) {}
    public record Reset(String temporaryPassword) {}
    public record PasswordChange(String currentPassword, String newPassword) {}
    public record Audit(long auditId, long actorId, String action, String targetKind, long targetId, String occurredAt) {}
    private static final String COLS = "staff_id,username,full_name,email,phone,role,active,must_change_password,created_at";
    private static final RowMapper<Staff> ROW = (r, i) -> new Staff(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getBoolean(7), r.getBoolean(8), r.getTimestamp(9).toInstant().toString());
    private final JdbcTemplate jdbc;
    private final AuthService auth;
    private final PasswordEncoder passwords;
    public StaffService(JdbcTemplate jdbc, AuthService auth, PasswordEncoder passwords) {
        this.jdbc = jdbc;
        this.auth = auth;
        this.passwords = passwords;
    }
    private static ResponseStatusException fail(HttpStatus status) {
        return new ResponseStatusException(status);
    }
    private static String text(String s, int max) {
        if (s == null || s.isBlank() || s.length()> max || s.codePoints().anyMatch(Character::isISOControl)) throw fail(HttpStatus.BAD_REQUEST);
        return s.strip();
    }
    private static String optional(String s, int max) {
        return s == null || s.isBlank() ? null : text(s, max);
    }
    private static String email(String s) {
        String v = optional(s, 254);
        if (v != null && !v.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw fail(HttpStatus.BAD_REQUEST);
        return v == null ? null : v.toLowerCase(Locale.ROOT);
    }
    private static boolean valid(String p) {
        return p != null && p.length() <= 72 && p.getBytes(StandardCharsets.UTF_8).length <= 72 && p.codePoints().noneMatch(Character::isISOControl);
    }
    private static String newPassword(String p) {
        if (!valid(p) || p.isBlank() || p.codePointCount(0, p.length())<12) throw fail(HttpStatus.BAD_REQUEST);
        return p;
    }
    private static long id(String subject) {
        return Long.parseLong(subject.substring(6));
    }
    private static <T> T one(List<T> l) {
        if (l.isEmpty()) throw fail(HttpStatus.NOT_FOUND);
        return l.get(0);
    }
    private long admin(Jwt jwt) {
        var who = auth.identity(jwt.getSubject());
        if (!"ADMIN".equals(who.role()) || who.mustChangePassword()) throw fail(HttpStatus.FORBIDDEN);
        return id(who.subject());
    }
    private void event(long actor, String action, long target) {
        jdbc.update("INSERT INTO staff_audit(actor_id,action,target_kind,target_id) VALUES (?,?,'STAFF',?)", actor, action, target);
    }
    private Staff target(long id) {
        return one(jdbc.query("SELECT " + COLS + " FROM staff_accounts WHERE staff_id=? AND role='STAFF' FOR UPDATE", ROW, id));
    }
    private static void page(int limit, int offset) {
        if (limit<1 || limit> 100 || offset<0 || offset> 10_000_000) throw fail(HttpStatus.BAD_REQUEST);
    }
    public List<Staff> list(Jwt jwt, int limit, int offset) {
        admin(jwt);
        page(limit, offset);
        return jdbc.query("SELECT " + COLS + " FROM staff_accounts ORDER BY staff_id LIMIT ? OFFSET ?", ROW, limit, offset);
    }
    @Transactional public Staff create(Jwt jwt, Create in) {
        long actor = admin(jwt);
        if (in == null) throw fail(HttpStatus.BAD_REQUEST);
        String username = text(in.username(), 80).toLowerCase(Locale.ROOT);
        if (!username.matches("[a-z0-9_.-]{3,80}")) throw fail(HttpStatus.BAD_REQUEST);
        try {
            Staff s = one(jdbc.query("INSERT INTO staff_accounts(username,full_name,email,phone,password_hash,role,must_change_password) VALUES (?,?,?,?,?,'STAFF',true) RETURNING " + COLS, ROW, username, text(in.fullName(), 120), email(in.email()), optional(in.phone(), 32), passwords.encode(newPassword(in.temporaryPassword()))));
            event(actor, "STAFF_CREATED", s.staffId());
            return s;
        } catch (DuplicateKeyException ex) {
            throw fail(HttpStatus.CONFLICT);
        }
    }
    @Transactional public Staff edit(Jwt jwt, long id, Edit in) {
        long actor = admin(jwt);
        target(id);
        if (in == null) throw fail(HttpStatus.BAD_REQUEST);
        Staff s = one(jdbc.query("UPDATE staff_accounts SET full_name=?,email=?,phone=? WHERE staff_id=? RETURNING " + COLS, ROW, text(in.fullName(), 120), email(in.email()), optional(in.phone(), 32), id));
        event(actor, "STAFF_UPDATED", id);
        return s;
    }
    @Transactional public Staff active(Jwt jwt, long id, Active in) {
        long actor = admin(jwt);
        Staff old = target(id);
        if (in == null || in.active() == null) throw fail(HttpStatus.BAD_REQUEST);
        if (old.active() == in.active()) return old;
        Staff s = one(jdbc.query("UPDATE staff_accounts SET active=?,session_version=session_version+1 WHERE staff_id=? RETURNING " + COLS, ROW, in.active(), id));
        event(actor, in.active() ? "STAFF_ACTIVATED" : "STAFF_DEACTIVATED", id);
        return s;
    }
    @Transactional public Staff reset(Jwt jwt, long id, Reset in) {
        long actor = admin(jwt);
        target(id);
        if (in == null) throw fail(HttpStatus.BAD_REQUEST);
        String password = newPassword(in.temporaryPassword());
        Staff s = one(jdbc.query("UPDATE staff_accounts SET password_hash=?,must_change_password=true,session_version=session_version+1 WHERE staff_id=? RETURNING " + COLS, ROW, passwords.encode(password), id));
        event(actor, "STAFF_PASSWORD_RESET", id);
        return s;
    }
    private record Secret(String hash, long version, boolean active) {}
    @Transactional public Map<String, Boolean> change(Jwt jwt, PasswordChange in) {
        auth.throttle(jwt.getSubject());
        long id = id(auth.identity(jwt.getSubject()).subject());
        if (in == null || !valid(in.currentPassword())) throw fail(HttpStatus.BAD_REQUEST);
        String next = newPassword(in.newPassword());
        Secret s = one(jdbc.query("SELECT password_hash,session_version,active FROM staff_accounts WHERE staff_id=? FOR UPDATE", (r, i) -> new Secret(r.getString(1), r.getLong(2), r.getBoolean(3)), id));
        Object version = jwt.getClaims().get("sv");
        if (!s.active() || !(version instanceof Number n) || n.longValue() != s.version()) throw fail(HttpStatus.UNAUTHORIZED);
        if (!passwords.matches(in.currentPassword(), s.hash()) || passwords.matches(next, s.hash())) throw fail(HttpStatus.BAD_REQUEST);
        jdbc.update("UPDATE staff_accounts SET password_hash=?,must_change_password=false,session_version=session_version+1 WHERE staff_id=?", passwords.encode(next), id);
        event(id, "PASSWORD_CHANGED", id);
        return Map.of("changed", true);
    }
    public List<Audit> audit(Jwt jwt, int limit, int offset) {
        admin(jwt);
        page(limit, offset);
        return jdbc.query("SELECT audit_id,actor_id,action,target_kind,target_id,occurred_at FROM staff_audit ORDER BY audit_id DESC LIMIT ? OFFSET ?", (r, i) -> new Audit(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4), r.getLong(5), r.getTimestamp(6).toInstant().toString()), limit, offset);
    }
}
