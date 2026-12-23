package com.grandazure.backend.controller;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.HotelRegistration;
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
    private final HotelRegistration registration;
    public AuthController(AuthService auth,HotelRegistration registration) { this.auth=auth; this.registration=registration; }
    public record Login(String accountType,String hotelId,String identifier,String password) {}
    @PostMapping(value="/auth/login",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthService.LoginResult> login(@RequestBody Login input, HttpServletRequest request) {
        if(input==null) return ResponseEntity.badRequest().build();
        String clientIp=request==null?null:request.getRemoteAddr();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.login(input.accountType(),input.hotelId(),input.identifier(),input.password(),clientIp));
    }
    /** Opens a new hotel and signs its administrator in. */
    @PostMapping(value="/auth/register",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthService.LoginResult> register(@RequestBody HotelRegistration.Request input,HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(registration.register(input,request.getRemoteAddr()));
    }
    @GetMapping("/auth/me")
    public ResponseEntity<AuthService.Profile> me(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.profile(jwt.getSubject()));
    }
    // Permission probes only, not operational staff endpoints.
    @GetMapping("/access/{area}") public Map<String,String> access(@PathVariable String area) { return Map.of("area",area,"access","GRANTED"); }
}
