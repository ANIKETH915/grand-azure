package com.grandazure.backend.service.reservation;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.AuthService;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

public final class GuestOperations extends ReservationSupport {
    public GuestOperations(JdbcTemplate jdbc, AuthService auth) {
        super(jdbc, auth);
    }

    private static String optionalAddress(String address) {
        return address == null || address.isBlank() ? null : text(address, 500);
    }

    public List<Guest> guests(String subject, int limit, int offset) {
        return guests(subject, null, limit, offset);
    }

    public List<Guest> guests(String subject, String q, int limit, int offset) {
        actor(subject, "ADMIN", "STAFF");
        page(limit, offset);
        String query = filterText(q);
        if (query == null) {
            return jdbc.query("SELECT customer_id,full_name,email,phone,address FROM customers ORDER BY customer_id LIMIT ? OFFSET ?", GUEST, limit, offset);
        }
        String pat = likePattern(query);
        return jdbc.query("SELECT customer_id,full_name,email,phone,address FROM customers WHERE LOWER(full_name) LIKE ? ESCAPE '\\' OR LOWER(email) LIKE ? ESCAPE '\\' OR LOWER(COALESCE(phone,'')) LIKE ? ESCAPE '\\' OR CAST(customer_id AS text) LIKE ? ESCAPE '\\' ORDER BY customer_id LIMIT ? OFFSET ?", GUEST, pat, pat, pat, pat, limit, offset);
    }

    public Guest createGuest(String subject, GuestInput in) {
        actor(subject, "ADMIN", "STAFF");
        if (in == null) throw bad();
        String email = text(in.email(), 254).toLowerCase(Locale.ROOT);
        if (!email.matches("[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)+")) throw bad("Enter a valid email address.");
        String phone = in.phone() == null || in.phone().isBlank() ? null : text(in.phone(), 32);
        try {
            return one(jdbc.query("INSERT INTO customers(full_name,email,phone,address) VALUES (?,?,?,?) RETURNING customer_id,full_name,email,phone,address", GUEST, text(in.fullName(), 120), email, phone, optionalAddress(in.address())));
        }
        catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, "A guest with this email already exists.");
            throw ex;
        }
    }

    public Guest updateGuest(String subject, long customerId, GuestInput in) {
        var who = actor(subject, "ADMIN", "STAFF");
        if (in == null) throw bad();
        id(customerId);
        String email = text(in.email(), 254).toLowerCase(Locale.ROOT);
        if (!email.matches("[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)+")) throw bad("Enter a valid email address.");
        String phone = in.phone() == null || in.phone().isBlank() ? null : text(in.phone(), 32);
        try {
            Guest result = one(jdbc.query("UPDATE customers SET full_name=?,email=?,phone=?,address=? WHERE customer_id=? RETURNING customer_id,full_name,email,phone,address", GUEST, text(in.fullName(), 120), email, phone, optionalAddress(in.address()), customerId));
            jdbc.update("INSERT INTO staff_audit(actor_id,action,target_kind,target_id) VALUES (?,'GUEST_UPDATED','GUEST',?)", Long.parseLong(who.subject().substring(6)), customerId);
            return result;
        } catch (DataIntegrityViolationException ex) {
            mapConstraint(ex, "A guest with this email already exists.");
            throw ex;
        }
    }
}
