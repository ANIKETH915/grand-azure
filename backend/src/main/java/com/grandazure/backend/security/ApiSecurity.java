package com.grandazure.backend.security;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.DemoSessions;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.transaction.TransactionException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration(proxyBeanMethods=false)
@EnableWebSecurity
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public class ApiSecurity {
    /** Whether the server runs and can work. None of these say more than "UP" or "DOWN". */
    private static final String[] OPEN={"/api/v1/status","/actuator/health","/actuator/health/liveness","/actuator/health/readiness"};
    public static List<String> parseAllowedOrigins(String raw, boolean localDefault) {
        List<String> origins = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return localDefault ? List.of("http://127.0.0.1:5173", "http://localhost:5173") : List.of();
        }
        for (String token : raw.split(",")) {
            String candidate = token.strip();
            if (candidate.isEmpty()) continue;
            if ("*".equals(candidate) || candidate.contains("*")) {
                throw new IllegalStateException("Wildcard CORS origins are prohibited in GRANDAZURE_ALLOWED_ORIGINS.");
            }
            URI uri;
            try { uri = URI.create(candidate); }
            catch (IllegalArgumentException ex) { throw new IllegalStateException("Invalid origin in GRANDAZURE_ALLOWED_ORIGINS: " + candidate); }
            String scheme = uri.getScheme();
            String host = uri.getHost();
            boolean loopback = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host) || "::1".equals(host);
            if (!"https".equalsIgnoreCase(scheme) && !(loopback && "http".equalsIgnoreCase(scheme))) {
                throw new IllegalStateException("Non-local origins in GRANDAZURE_ALLOWED_ORIGINS must use https://");
            }
            if (host == null || (uri.getRawPath() != null && !uri.getRawPath().isEmpty()) || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new IllegalStateException("CORS origin must contain scheme, host, and optional port only: " + candidate);
            }
            origins.add(candidate);
        }
        return origins.isEmpty() && localDefault
                ? List.of("http://127.0.0.1:5173", "http://localhost:5173")
                : List.copyOf(origins);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(Environment env) {
        String addr = env.getProperty("server.address", "127.0.0.1");
        boolean localDefault = "127.0.0.1".equals(addr) || "localhost".equalsIgnoreCase(addr);
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(parseAllowedOrigins(env.getProperty("GRANDAZURE_ALLOWED_ORIGINS"), localDefault));
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        cfg.setAllowCredentials(false);
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", cfg);
        CorsConfiguration healthCfg = new CorsConfiguration();
        healthCfg.setAllowedOrigins(cfg.getAllowedOrigins());
        healthCfg.setAllowedMethods(List.of("GET", "OPTIONS"));
        healthCfg.setAllowedHeaders(List.of("Accept"));
        healthCfg.setAllowCredentials(false);
        healthCfg.setMaxAge(3600L);
        source.registerCorsConfiguration("/actuator/health/**", healthCfg);
        return source;
    }

    private void common(HttpSecurity http) throws Exception {
        // Bearer tokens only. No cookie/session authentication, no form login or HTTP Basic.
        http.cors(Customizer.withDefaults())
                .csrf(c->c.disable()).httpBasic(c->c.disable()).formLogin(c->c.disable())
                .logout(c->c.disable()).requestCache(c->c.disable())
                .sessionManagement(c->c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(c->c.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
    }
    @Bean @Profile("!postgres") SecurityFilterChain foundation(HttpSecurity http) throws Exception {
        common(http);
        http.authorizeHttpRequests(a->a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(OPEN).permitAll().anyRequest().denyAll());
        return http.build();
    }
    /**
     * A signed-in request checks its account in the database before any controller runs. If the
     * database fails there, answer through ApiExceptionHandler (503) rather than as a bare 500.
     */
    private static OncePerRequestFilter databaseFailures(HandlerExceptionResolver errors) {
        return new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                try { chain.doFilter(request, response); }
                catch (DataAccessException | TransactionException ex) {
                    if (response.isCommitted() || errors.resolveException(request, response, null, ex) == null) throw ex;
                }
            }
        };
    }
    @Bean @Profile("postgres") SecurityFilterChain postgres(HttpSecurity http, AuthService accounts, DemoSessions demos,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        common(http);
        http.addFilterBefore(databaseFailures(errors), BearerTokenAuthenticationFilter.class);
        JwtAuthenticationConverter converter=new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> AuthConfiguration.isDemoSubject(jwt.getSubject())
                ? demos.authorities(jwt) : accounts.authorities(jwt));
        http.oauth2ResourceServer(o->o.jwt(c->c.jwtAuthenticationConverter(converter)))
            .authorizeHttpRequests(a->a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(OPEN).permitAll()
                .requestMatchers(HttpMethod.POST,"/api/v1/auth/login","/api/v1/auth/register","/api/v1/demo/session").permitAll()
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/me","/api/v1/demo/auth/me","/api/v1/demo/dashboard","/api/v1/demo/samples").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.DELETE,"/api/v1/demo/session").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/access/admin","/api/v1/demo/access/finance","/api/v1/demo/audit").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/access/reception","/api/v1/demo/access/housekeeping").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/rooms/available","/api/v1/demo/rooms").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/demo/rooms").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.PUT,"/api/v1/demo/rooms/*/status").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.PUT,"/api/v1/demo/rooms/*").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/guests").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/demo/guests").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.PUT,"/api/v1/demo/guests/*").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/bookings","/api/v1/demo/bookings/*").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/demo/bookings","/api/v1/demo/bookings/*/cancel","/api/v1/demo/bookings/*/check-in","/api/v1/demo/bookings/*/check-out").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.PUT,"/api/v1/demo/bookings/*").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/operations/invoice/*").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/operations/pricing","/api/v1/demo/operations/rules","/api/v1/demo/operations/settings","/api/v1/demo/operations/analytics","/api/v1/demo/operations/closing","/api/v1/demo/operations/audit").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.POST,"/api/v1/demo/operations/service-save","/api/v1/demo/operations/discount","/api/v1/demo/operations/refund","/api/v1/demo/operations/rule-save","/api/v1/demo/operations/price-apply","/api/v1/demo/operations/settings-save","/api/v1/demo/operations/close-day","/api/v1/demo/operations/inventory-save","/api/v1/demo/operations/room-hold","/api/v1/demo/operations/room-release").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/operations/*").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/demo/operations/*").hasAnyRole("DEMO_ADMIN","DEMO_STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/demo/staff").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.POST,"/api/v1/demo/staff","/api/v1/demo/staff/*/reset-password").hasRole("DEMO_ADMIN")
                .requestMatchers(HttpMethod.PUT,"/api/v1/demo/staff/*","/api/v1/demo/staff/*/active").hasRole("DEMO_ADMIN")
                .requestMatchers("/api/v1/demo/**").denyAll()
                .requestMatchers(HttpMethod.GET,"/api/v1/auth/me").hasAnyRole("ADMIN","STAFF","PASSWORD_CHANGE")
                .requestMatchers(HttpMethod.POST,"/api/v1/auth/password").hasAnyRole("ADMIN","STAFF","PASSWORD_CHANGE")
                .requestMatchers("/api/v1/staff","/api/v1/staff/**","/api/v1/audit").hasRole("ADMIN")
                .requestMatchers("/api/v1/operations/**").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.PUT,"/api/v1/guests/*").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/access/admin").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET,"/api/v1/access/reception").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/access/housekeeping").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/access/finance").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET,"/api/v1/rooms/available").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/rooms").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/rooms").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT,"/api/v1/rooms/*/status").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.PUT,"/api/v1/rooms/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET,"/api/v1/guests").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/guests").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.GET,"/api/v1/bookings","/api/v1/bookings/*").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/bookings","/api/v1/bookings/*/cancel").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.PUT,"/api/v1/bookings/*").hasAnyRole("ADMIN","STAFF")
                .requestMatchers(HttpMethod.POST,"/api/v1/bookings/*/check-in","/api/v1/bookings/*/check-out").hasAnyRole("ADMIN","STAFF")
                .anyRequest().denyAll());
        return http.build();
    }
}
