package com.grandazure.backend.service;

import java.security.SecureRandom;
import java.util.*;
import javax.crypto.SecretKey;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Opens a new, empty hotel with its first administrator. Either all of it exists afterwards or none of it. */
@Service
@Profile("postgres")
public class HotelRegistration {
    /** Anything else a caller adds, such as a role or a hotel id, is ignored. */
    public record Request(String fullName, String hotelName, String email, String phone, String location, String password, String confirmPassword) {}

    private static final long REGISTER_LOCK = 817203443L;
    private static final int PER_CLIENT_HOUR = 3, PER_HOUR = 30;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final AuthService auth;
    private final PasswordEncoder passwords;
    private final HotelWorkspaces hotels;
    private final SecretKey key;
    private final boolean open;
    private final int mostHotels;

    public HotelRegistration(JdbcTemplate jdbc, PlatformTransactionManager manager, AuthService auth, PasswordEncoder passwords, HotelWorkspaces hotels, SecretKey key, Environment env) {
        this.jdbc = jdbc;
        this.auth = auth;
        this.passwords = passwords;
        this.hotels = hotels;
        this.key = key;
        tx = new TransactionTemplate(manager);
        open = !"false".equalsIgnoreCase(env.getProperty("GRANDAZURE_REGISTRATION_ENABLED", "true").strip());
        String most = env.getProperty("GRANDAZURE_MAX_HOTELS", "").strip();
        if (!most.isEmpty() && !most.matches("[1-9][0-9]{0,4}")) throw new IllegalStateException("GRANDAZURE_MAX_HOTELS must be a whole number from 1 to 99999.");
        mostHotels = most.isEmpty() ? 200 : Integer.parseInt(most);
    }

    private static ResponseStatusException bad(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private static String text(String s, int max, String reason) {
        if (s == null || s.isBlank() || s.strip().length() > max || s.codePoints().anyMatch(Character::isISOControl)) throw bad(reason);
        return s.strip();
    }

    static String email(String s) {
        String v = text(s, 254, "Enter a valid email address.").toLowerCase(Locale.ROOT);
        if (!v.matches("[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)+")) throw bad("Enter a valid email address.");
        return v;
    }

    public AuthService.LoginResult register(Request in, String address) {
        if (!open) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "New hotels can't be registered on this server.");
        if (in == null) throw bad("Fill in the form first.");
        String name = text(in.fullName(), 120, "Enter your full name."), hotel = text(in.hotelName(), 120, "Enter the hotel's name."), email = email(in.email()),
                place = text(in.location(), 255, "Enter where the hotel is."), phone = in.phone() == null || in.phone().isBlank() ? null : text(in.phone(), 32, "Check the phone number.");
        if (phone != null && !phone.matches("\\+?[0-9 ()./-]{5,31}")) throw bad("Check the phone number.");
        String password = Passwords.chosen(in.password());
        if (!password.equals(in.confirmPassword())) throw bad("The two passwords do not match.");
        if (password.equalsIgnoreCase(email)) throw bad("Choose a password that is not your email address.");
        // Counted before the slow password hash, so a flood of requests stays cheap.
        auth.throttle("register:" + address);
        String hash = passwords.encode(password);
        byte[] client = ClientKeys.of(key, "grandazure-register:v1", address);
        String subject;
        try {
            subject = tx.execute(status -> create(name, hotel, email, phone, place, hash, client));
        } catch (DuplicateKeyException ex) {
            throw taken();
        }
        return auth.start(subject);
    }

    private static ResponseStatusException taken() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "There is already an account with this email address. Sign in instead.");
    }

    private String create(String name, String hotel, String email, String phone, String place, String hash, byte[] client) {
        jdbc.queryForObject("SELECT set_config('lock_timeout','8s',true)||set_config('statement_timeout','30s',true)", String.class);
        // One registration at a time: the limits, the hotel code and the email check all see the one before.
        jdbc.query("SELECT pg_advisory_xact_lock(" + REGISTER_LOCK + ")", r -> {});
        if (count("SELECT count(*) FROM grandazure_hotels.admin_logins WHERE email=?", email) > 0) throw taken();
        jdbc.update("DELETE FROM grandazure_hotels.registration_events WHERE created_at<=clock_timestamp()-INTERVAL '1 hour'");
        if (count("SELECT count(*) FROM grandazure_hotels.registration_events") >= PER_HOUR || count("SELECT count(*) FROM grandazure_hotels.registration_events WHERE client_key=?", client) >= PER_CLIENT_HOUR)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many hotels were registered just now. Try again in an hour.");
        if (count("SELECT count(*) FROM grandazure_hotels.hotels WHERE schema_name<>'public'") >= mostHotels)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This server can't take more hotels at the moment.");

        String id = UUID.randomUUID().toString(), schema = HotelWorkspaces.schemaOf(id);
        jdbc.update("INSERT INTO grandazure_hotels.hotels(hotel_id,hotel_code,schema_name) VALUES (?::uuid,?,?)", id, code(hotel), schema);
        jdbc.query("SELECT grandazure_hotels.create_tables(?)", r -> {}, schema);
        hotels.enter(schema);
        long staff = jdbc.queryForObject("INSERT INTO staff_accounts(username,full_name,email,phone,password_hash,role) VALUES ('admin',?,?,?,?,'ADMIN') RETURNING staff_id", Long.class, name, email, phone, hash);
        // Room tax is left out: the first bill cannot be opened until the administrator has set it.
        // The hotel day needs no row; it is today until the first daily closing.
        for (var s : Map.of("hotel_name", hotel, "hotel_address", place, "currency", "INR", "check_in_time", "14:00", "check_out_time", "11:00").entrySet())
            jdbc.update("INSERT INTO app_settings(setting_key,setting_value) VALUES (?,?)", s.getKey(), s.getValue());
        jdbc.update("INSERT INTO staff_audit(actor_id,action,target_kind,target_id) VALUES (?,'HOTEL_REGISTERED','SETTINGS',0)", staff);
        jdbc.update("INSERT INTO grandazure_hotels.admin_logins(email,hotel_id,staff_id) VALUES (?,?::uuid,?)", email, id, staff);
        jdbc.update("INSERT INTO grandazure_hotels.registration_events(client_key) VALUES (?)", client);
        return "hotel:" + id + ":staff:" + staff;
    }

    /** Easy to read out: up to four letters of the hotel's name and four digits. */
    private String code(String hotel) {
        String letters = java.text.Normalizer.normalize(hotel, java.text.Normalizer.Form.NFD).toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
        letters = letters.length() < 3 ? "HOTEL" : letters.substring(0, Math.min(4, letters.length()));
        for (int i = 0; ; i++) {
            int digits = i < 20 ? 4 : 7;
            String code = letters + String.format("%0" + digits + "d", RANDOM.nextInt((int) Math.pow(10, digits)));
            if (count("SELECT count(*) FROM grandazure_hotels.hotels WHERE hotel_code=?", code) == 0) return code;
        }
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
