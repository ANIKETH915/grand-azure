package com.grandazure.backend.service;

import com.grandazure.backend.service.operations.OperationsEngine;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Public Spring transaction boundary for advanced hotel operations. */
@Service
@Profile("postgres")
public class OperationsService {
    private final OperationsEngine engine;
    public OperationsService(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        engine = new OperationsEngine(db, auth, reservations);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Map<String, Object>> read(String subject, String view, Map<String, String> p) {
        return engine.read(subject, view, p);
    }

    @Transactional
    public Map<String, Object> write(String subject, String action, Map<String, String> p) {
        return engine.write(subject, action, p);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> invoicePdf(String subject, long bookingId) {
        return engine.invoicePdf(subject, bookingId);
    }
}
