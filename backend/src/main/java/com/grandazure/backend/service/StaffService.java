package com.grandazure.backend.service;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service @Profile("postgres")
public class StaffService {
    public record Staff(long staffId, String username, String fullName, String email, String phone, String department, String role, boolean active, boolean mustChangePassword, String createdAt) {}
    /** `role` may be left out; STAFF is the only one an administrator can give. */
    public record Create(String username, String fullName, String email, String phone, String department, String role, Boolean active, String temporaryPassword) {}
    public record Edit(String fullName, String email, String phone, String department) {}
    public record Active(Boolean active) {}
    public record Reset(String temporaryPassword) {}
    public record PasswordChange(String currentPassword, String newPassword) {}
    public record Audit(long auditId, long actorId, String action, String targetKind, long targetId, String occurredAt) {}
    private static final String COLS = "staff_id,username,full_name,email,phone,department,role,active,must_change_password,created_at";
    private static final RowMapper<Staff> ROW = (r, i) -> new Staff(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7), r.getBoolean(8), r.getBoolean(9), r.getTimestamp(10).toInstant().toString());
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
    private static ResponseStatusException bad(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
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
        if (v != null && !v.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw bad("Enter a valid email address.");
        return v == null ? null : v.toLowerCase(Locale.ROOT);
    }
    private static long id(String subject) {
        return Long.parseLong(subject.substring(6));
    }
    private static <T> T one(List<T> l) {
        if (l.isEmpty()) throw fail(HttpStatus.NOT_FOUND);
        return l.get(0);
    }
    private long admin(String subject) {
        var who = auth.identity(subject);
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
    /** `q` looks in the name, staff ID, email, phone and department. */
    public List<Staff> list(String subject, String q, Boolean active, int limit, int offset) {
        admin(subject);
        page(limit, offset);
        String words = q == null || q.isBlank() ? null : "%" + text(q, 120).toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return jdbc.query("SELECT " + COLS + " FROM staff_accounts WHERE (CAST(? AS boolean) IS NULL OR active=?) AND (CAST(? AS text) IS NULL OR LOWER(concat_ws(' ',full_name,username,email,phone,department)) LIKE ? ESCAPE '\\') ORDER BY staff_id LIMIT ? OFFSET ?", ROW, active, active, words, words, limit, offset);
    }
    @Transactional public Staff create(String subject, Create in) {
        long actor = admin(subject);
        if (in == null) throw fail(HttpStatus.BAD_REQUEST);
        String username = text(in.username(), 80).toLowerCase(Locale.ROOT);
        if (!username.matches("[a-z0-9_.-]{3,80}")) throw bad("The staff ID must have 3 to 80 letters, digits, dots, dashes or underscores.");
        if (in.role() != null && !"STAFF".equals(in.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only staff accounts can be added here.");
        try {
            Staff s = one(jdbc.query("INSERT INTO staff_accounts(username,full_name,email,phone,department,active,password_hash,role,must_change_password) VALUES (?,?,?,?,?,?,?,'STAFF',true) RETURNING " + COLS, ROW, username, text(in.fullName(), 120), email(in.email()), optional(in.phone(), 32), optional(in.department(), 60), !Boolean.FALSE.equals(in.active()), passwords.encode(Passwords.chosen(in.temporaryPassword()))));
            event(actor, "STAFF_CREATED", s.staffId());
            return s;
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This staff ID is already in use in your hotel.");
        }
    }
    @Transactional public Staff edit(String subject, long id, Edit in) {
        long actor = admin(subject);
        target(id);
        if (in == null) throw fail(HttpStatus.BAD_REQUEST);
        Staff s = one(jdbc.query("UPDATE staff_accounts SET full_name=?,email=?,phone=?,department=? WHERE staff_id=? RETURNING " + COLS, ROW, text(in.fullName(), 120), email(in.email()), optional(in.phone(), 32), optional(in.department(), 60), id));
        event(actor, "STAFF_UPDATED", id);
        return s;
    }
    @Transactional public Staff active(String subject, long id, Active in) {
        long actor = admin(subject);
        Staff old = target(id);
        if (in == null || in.active() == null) throw fail(HttpStatus.BAD_REQUEST);
        if (old.active() == in.active()) return old;
        Staff s = one(jdbc.query("UPDATE staff_accounts SET active=?,session_version=session_version+1 WHERE staff_id=? RETURNING " + COLS, ROW, in.active(), id));
        event(actor, in.active() ? "STAFF_ACTIVATED" : "STAFF_DEACTIVATED", id);
        return s;
    }
    @Transactional public Staff reset(String subject, long id, Reset in) {
        long actor = admin(subject);
        target(id);
        if (in == null) throw fail(HttpStatus.BAD_REQUEST);
        String password = Passwords.chosen(in.temporaryPassword());
        Staff s = one(jdbc.query("UPDATE staff_accounts SET password_hash=?,must_change_password=true,session_version=session_version+1 WHERE staff_id=? RETURNING " + COLS, ROW, passwords.encode(password), id));
        event(actor, "STAFF_PASSWORD_RESET", id);
        return s;
    }
    private record Secret(String hash, long version, boolean active) {}
    @Transactional public Map<String, Boolean> change(String subject, Object version, PasswordChange in) {
        long id = id(auth.identity(subject).subject());
        if (in == null || !Passwords.readable(in.currentPassword())) throw fail(HttpStatus.BAD_REQUEST);
        String next = Passwords.chosen(in.newPassword());
        Secret s = one(jdbc.query("SELECT password_hash,session_version,active FROM staff_accounts WHERE staff_id=? FOR UPDATE", (r, i) -> new Secret(r.getString(1), r.getLong(2), r.getBoolean(3)), id));
        if (!s.active() || !(version instanceof Number n) || n.longValue() != s.version()) throw fail(HttpStatus.UNAUTHORIZED);
        if (!passwords.matches(in.currentPassword(), s.hash())) throw bad("The current password is not correct.");
        if (passwords.matches(next, s.hash())) throw bad("Choose a password different from the current one.");
        jdbc.update("UPDATE staff_accounts SET password_hash=?,must_change_password=false,session_version=session_version+1 WHERE staff_id=?", passwords.encode(next), id);
        event(id, "PASSWORD_CHANGED", id);
        return Map.of("changed", true);
    }
    public List<Audit> audit(String subject, int limit, int offset) {
        admin(subject);
        page(limit, offset);
        return jdbc.query("SELECT audit_id,actor_id,action,target_kind,target_id,occurred_at FROM staff_audit ORDER BY audit_id DESC LIMIT ? OFFSET ?", (r, i) -> new Audit(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4), r.getLong(5), r.getTimestamp(6).toInstant().toString()), limit, offset);
    }
}
