package com.grandazure.backend.service;

import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs a request inside the hotel of the signed-in account. The hotel comes only from the signed session,
 * never from anything the caller sends. A registered hotel has its own tables, so a record number of
 * another hotel simply does not exist here.
 *
 * Sessions of the hotel in "public" are "staff:7"; of a registered hotel "hotel:&lt;id&gt;:staff:7". Every
 * service only accepts the short form, so one that is called without this class refuses the second kind.
 */
@Service
@Profile("postgres")
public class HotelWorkspaces {
    private static final String UUID_FORM = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final Pattern REGISTERED = Pattern.compile("hotel:(" + UUID_FORM + "):(staff:[1-9][0-9]{0,18})");
    private final JdbcTemplate jdbc;
    private final TransactionTemplate change, snapshot;

    public HotelWorkspaces(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        change = new TransactionTemplate(manager);
        snapshot = new TransactionTemplate(manager);
        snapshot.setReadOnly(true);
        snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public static boolean isRegisteredSubject(String subject) {
        return subject != null && REGISTERED.matcher(subject).matches();
    }

    static String schemaOf(String hotelId) {
        return "ga_h_" + hotelId.replace("-", "");
    }

    /** The schema of the account's hotel, safe to put into SQL: "public" or one built from a checked id. */
    static String schema(String subject) {
        var m = REGISTERED.matcher(subject);
        return m.matches() ? schemaOf(m.group(1)) : "public";
    }

    static String localSubject(String subject) {
        var m = REGISTERED.matcher(subject);
        return m.matches() ? m.group(2) : subject;
    }

    /** One request that may change records. */
    public <T> T run(Jwt session, Function<String, T> work) {
        return within(change, session.getSubject(), work);
    }

    /** One request that reads several things which must agree with each other. */
    public <T> T read(Jwt session, Function<String, T> work) {
        return within(snapshot, session.getSubject(), work);
    }

    private <T> T within(TransactionTemplate tx, String subject, Function<String, T> work) {
        if (!isRegisteredSubject(subject)) return work.apply(subject);
        return tx.execute(status -> {
            enter(schema(subject));
            return work.apply(localSubject(subject));
        });
    }

    /** Until the transaction ends, unqualified table names mean this hotel's tables. "public" is left out on purpose. */
    void enter(String schema) {
        jdbc.queryForObject("SELECT pg_catalog.set_config('search_path',?,true)", String.class, "pg_catalog, " + schema + ", pg_temp");
    }
}
