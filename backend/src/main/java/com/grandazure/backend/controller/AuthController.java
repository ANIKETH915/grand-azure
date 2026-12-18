package com.grandazure.backend.controller;

import com.grandazure.backend.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("postgres")
@RequestMapping("/api/v1")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth=auth; }
    public record Login(String accountType,String identifier,String password) {}
    @PostMapping(value="/auth/login",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthService.LoginResult> login(@RequestBody Login input, HttpServletRequest request) {
        if(input==null) return ResponseEntity.badRequest().build();
        String clientIp=request==null?null:request.getRemoteAddr();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.login(input.accountType(),input.identifier(),input.password(),clientIp));
    }
    @GetMapping("/auth/me")
    public ResponseEntity<AuthService.Identity> me(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.identity(jwt.getSubject()));
    }
    // Permission probes only, not operational staff endpoints.
    @GetMapping("/access/{area}") public Map<String,String> access(@PathVariable String area) { return Map.of("area",area,"access","GRANTED"); }
}
