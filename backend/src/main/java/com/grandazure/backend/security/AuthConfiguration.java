package com.grandazure.backend.security;

import com.grandazure.backend.service.HotelWorkspaces;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.time.Duration;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@Configuration(proxyBeanMethods=false)
@Profile("postgres")
public class AuthConfiguration {
    public static final String ISSUER="grand-azure-backend", AUDIENCE="grand-azure-clients", DEMO_AUDIENCE="grand-azure-demo";
    public static boolean isDemoSubject(String subject) {
        return subject!=null && subject.matches("demo:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
    @Bean public SecretKey tokenKey(Environment env) {
        String value=env.getProperty("GRANDAZURE_JWT_SECRET");
        if (value == null || value.isBlank() || value.contains("REPLACE_WITH_") || value.contains("CHANGE_ME")) {
            throw new IllegalStateException("Missing or unconfigured GRANDAZURE_JWT_SECRET (must contain 32-64 random bytes in Base64).");
        }
        byte[] bytes;
        try { bytes=Base64.getDecoder().decode(value.strip()); }
        catch (IllegalArgumentException ex) { throw new IllegalStateException("GRANDAZURE_JWT_SECRET must be valid Base64."); }
        if(bytes.length<32 || bytes.length>64) throw new IllegalStateException("GRANDAZURE_JWT_SECRET must contain 32-64 random bytes in Base64.");
        boolean distinct=false;
        for(byte b:bytes) if(b!=bytes[0]) { distinct=true; break; }
        if(!distinct) throw new IllegalStateException("GRANDAZURE_JWT_SECRET must be randomly generated.");
        return new SecretKeySpec(bytes,"HmacSHA256");
    }
    @Bean JwtEncoder jwtEncoder(SecretKey key) {
        return NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
    }
    @Bean JwtDecoder jwtDecoder(SecretKey key) {
        NimbusJwtDecoder decoder=NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> claims=jwt -> {
            boolean demo=isDemoSubject(jwt.getSubject());
            boolean audience=jwt.getAudience()!=null && (demo
                    ? jwt.getAudience().equals(java.util.List.of(DEMO_AUDIENCE))
                    : jwt.getAudience().contains(AUDIENCE) && !jwt.getAudience().contains(DEMO_AUDIENCE));
            boolean subject=demo || (jwt.getSubject()!=null && (jwt.getSubject().matches("staff:[1-9][0-9]{0,18}") || HotelWorkspaces.isRegisteredSubject(jwt.getSubject())));
            if(audience && subject && jwt.getIssuedAt()!=null && jwt.getExpiresAt()!=null
                    && jwt.getExpiresAt().isAfter(jwt.getIssuedAt())
                    && Duration.between(jwt.getIssuedAt(),jwt.getExpiresAt()).compareTo(demo?Duration.ofHours(2):Duration.ofMinutes(15))<=0
                    && !jwt.getIssuedAt().isAfter(java.time.Instant.now().plusSeconds(30))) return OAuth2TokenValidatorResult.success();
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(Duration.ZERO),new JwtIssuerValidator(ISSUER),claims));
        return decoder;
    }
}
