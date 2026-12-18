package com.grandazure.backend.service;

import com.grandazure.backend.security.AuthConfiguration;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("postgres")
public class DemoSessions {
    private static final Logger LOG=LoggerFactory.getLogger(DemoSessions.class);
    // Reserved independently of the existing billing advisory lock.
    private static final long CREATE_LOCK=817203442L;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JwtEncoder encoder;
    private final SecretKey key;
    private final Environment env;

    public DemoSessions(JdbcTemplate jdbc, PlatformTransactionManager manager, JwtEncoder encoder,
                        SecretKey key, Environment env) {
        this.jdbc=jdbc;
        this.encoder=encoder;
        this.key=key;
        this.env=env;
        tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record SessionInfo(UUID workspaceId, String role, Instant createdAt, Instant expiresAt) {}
    public record SessionResult(String accessToken, String tokenType, long expiresIn, SessionInfo workspace) {}
    private static SessionInfo row(ResultSet rs, int i) throws SQLException {
        return new SessionInfo(rs.getObject("workspace_id",UUID.class),rs.getString("role"),
                rs.getTimestamp("created_at").toInstant(),rs.getTimestamp("expires_at").toInstant());
    }
    private boolean enabled() {
        return "true".equalsIgnoreCase(env.getProperty("GRANDAZURE_DEMO_ENABLED","false"));
    }
    private void requireEnabled() {
        if(!enabled()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    private static OAuth2AuthenticationException invalidToken() {
        return new OAuth2AuthenticationException(new OAuth2Error("invalid_token"));
    }
    private static ResponseStatusException busy() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Demo capacity reached. Try again later.");
    }

    // Never trust arbitrary X-Forwarded-For supplied by the visitor. When deployed
    // behind a proxy, configure only trusted proxy forwarding at the server.
    private byte[] clientKey(String address) {
        String normalized="unknown";
        if(address!=null && address.length()<=64 && (address.matches("[0-9.]+") || (address.contains(":") && address.matches("[0-9a-fA-F:.]+")))) {
            try { normalized=InetAddress.getByName(address).getHostAddress(); }
            catch(java.net.UnknownHostException ignored) { /* one shared fallback bucket */ }
        }
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(("grandazure-demo-client:v1:"+normalized).getBytes(StandardCharsets.UTF_8));
        } catch(GeneralSecurityException ex) { throw new IllegalStateException("Demo client key unavailable"); }
    }
    private void timeouts() {
        jdbc.execute("SET LOCAL lock_timeout = '5s'");
        jdbc.execute("SET LOCAL statement_timeout = '30s'");
    }
    private UUID workspaceId(Jwt jwt) {
        if(!enabled() || jwt==null || !AuthConfiguration.isDemoSubject(jwt.getSubject())
                || !List.of(AuthConfiguration.DEMO_AUDIENCE).equals(jwt.getAudience())
                || jwt.getExpiresAt()==null || !jwt.getExpiresAt().isAfter(Instant.now())) throw invalidToken();
        return UUID.fromString(jwt.getSubject().substring(5));
    }
    private SessionInfo find(UUID id, boolean lock) {
        List<SessionInfo> rows=jdbc.query("""
                SELECT w.workspace_id,w.role,w.created_at,w.expires_at
                FROM grandazure_demo.workspaces w JOIN grandazure_demo.provisioned p USING(workspace_id)
                WHERE w.workspace_id=? AND w.expires_at>clock_timestamp()
                """+(lock?" FOR UPDATE OF w":""),DemoSessions::row,id);
        if(rows.size()!=1) throw invalidToken();
        SessionInfo info=rows.get(0);
        if(lock && !Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT expires_at>clock_timestamp() FROM grandazure_demo.workspaces WHERE workspace_id=?",
                Boolean.class,id))) throw invalidToken();
        return info;
    }

    public SessionResult start(String role, String remoteAddress) {
        requireEnabled();
        if(!"ADMIN".equals(role) && !"STAFF".equals(role)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        byte[] client=clientKey(remoteAddress);
        return tx.execute(status -> {
            timeouts();
            jdbc.execute("SELECT pg_catalog.pg_advisory_xact_lock("+CREATE_LOCK+")");
            jdbc.update("DELETE FROM grandazure_demo.creation_events WHERE created_at<=clock_timestamp()-INTERVAL '1 minute'");
            // Creation throttles persist across processes/restarts, independently of logout.
            if(jdbc.queryForObject("SELECT count(*) FROM grandazure_demo.creation_events",Long.class)>=10
                    || jdbc.queryForObject("SELECT count(*) FROM grandazure_demo.creation_events WHERE client_key=?",Long.class,client)>=3)
                throw busy();

            List<Integer> slots=jdbc.queryForList("""
                    SELECT s FROM generate_series(1,20) AS g(s)
                    WHERE NOT EXISTS(SELECT 1 FROM grandazure_demo.workspaces w WHERE w.global_slot=g.s)
                    ORDER BY s LIMIT 1
                    """,Integer.class);
            List<Integer> clientSlots=jdbc.queryForList("""
                    SELECT s FROM generate_series(1,2) AS g(s)
                    WHERE NOT EXISTS(SELECT 1 FROM grandazure_demo.workspaces w WHERE w.client_key=? AND w.client_slot=g.s)
                    ORDER BY s LIMIT 1
                    """,Integer.class,client);
            if(slots.isEmpty() || clientSlots.isEmpty()) throw busy();
            UUID id=UUID.randomUUID();
            SessionInfo info=jdbc.queryForObject("""
                    INSERT INTO grandazure_demo.workspaces(workspace_id,role,client_key,global_slot,client_slot)
                    VALUES (?,?,?,?,?) RETURNING workspace_id,role,created_at,expires_at
                    """,DemoSessions::row,id,role,client,slots.get(0),clientSlots.get(0));
            // Allocation, DDL, actor creation and rate-limit accounting are atomic.
            jdbc.query("SELECT grandazure_demo.provision_workspace(?)",rs -> {},id);
            jdbc.update("INSERT INTO grandazure_demo.creation_events(client_key) VALUES (?)",client);

            JwtClaimsSet claims=JwtClaimsSet.builder().issuer(AuthConfiguration.ISSUER)
                    .audience(List.of(AuthConfiguration.DEMO_AUDIENCE)).subject("demo:"+id)
                    .issuedAt(info.createdAt()).expiresAt(info.expiresAt()).id(UUID.randomUUID().toString()).build();
            String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
            long remaining=Math.max(0,info.expiresAt().getEpochSecond()-Instant.now().getEpochSecond());
            if(remaining==0) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
            return new SessionResult(token,"Bearer",remaining,info);
        });
    }

    public Collection<GrantedAuthority> authorities(Jwt jwt) {
        SessionInfo info=find(workspaceId(jwt),false);
        return List.of(new SimpleGrantedAuthority("ROLE_DEMO_"+info.role()));
    }
    public SessionInfo me(Jwt jwt) {
        return find(workspaceId(jwt),false);
    }
    public void end(Jwt jwt) {
        UUID id=workspaceId(jwt);
        tx.executeWithoutResult(status -> {
            timeouts();
            find(id,true);
            jdbc.query("SELECT grandazure_demo.release_workspace(?)",rs -> {},id);
        });
    }

    // Integration boundary for future explicit demo-only operation endpoints.
    // The callback must be synchronous and use this same transaction/JdbcTemplate;
    // never invoke REQUIRES_NEW, switch data sources, or resolve clients from user IDs.
    // Currently no HTTP controller exposes this boundary or any hotel operation.
    public <T> T withWorkspace(Jwt jwt, Function<String,T> operation) {
        UUID id=workspaceId(jwt);
        return tx.execute(status -> {
            timeouts();
            find(id,true);
            String schema="ga_dw_"+id.toString().replace("-","");
            jdbc.queryForObject("SELECT pg_catalog.set_config('search_path',?,true)",String.class,
                    "pg_catalog, "+schema+", pg_temp");
            T result=operation.apply("staff:1");
            // Roll back writes if expiry was crossed while the operation ran.
            workspaceId(jwt);
            find(id,false);
            return result;
        });
    }

    @Scheduled(initialDelay=1000, fixedDelay=60000)
    public void reapExpired() {
        // Default-off installs never run recurring demo queries.
        if(!enabled()) return;
        try {
            List<UUID> expired=jdbc.queryForList("""
                    SELECT workspace_id FROM grandazure_demo.workspaces
                    WHERE expires_at<=clock_timestamp() ORDER BY expires_at LIMIT 20
                    """,UUID.class);
            for(UUID id:expired) {
                try {
                    tx.executeWithoutResult(status -> {
                        timeouts();
                        List<UUID> locked=jdbc.queryForList("""
                                SELECT workspace_id FROM grandazure_demo.workspaces
                                WHERE workspace_id=? AND expires_at<=clock_timestamp()
                                FOR UPDATE SKIP LOCKED
                                """,UUID.class,id);
                        if(!locked.isEmpty()) jdbc.query("SELECT grandazure_demo.release_workspace(?)",rs -> {},id);
                    });
                } catch(RuntimeException ex) {
                    LOG.warn("Expired demo workspace cleanup will be retried; inspect database health and schema dependencies.");
                }
            }
            tx.executeWithoutResult(status -> {
                timeouts();
                jdbc.update("DELETE FROM grandazure_demo.creation_events WHERE created_at<=clock_timestamp()-INTERVAL '1 minute'");
            });
        } catch(RuntimeException ex) {
            LOG.warn("Demo cleanup temporarily unavailable; will retry.");
        }
    }
}
