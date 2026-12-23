package com.grandazure.backend.controller;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.HotelWorkspaces;
import com.grandazure.backend.service.StaffService;
import com.grandazure.backend.service.StaffService.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("postgres") @RequestMapping("/api/v1")
public class StaffController {
    private final StaffService service;
    private final HotelWorkspaces hotels;
    private final AuthService auth;
    public StaffController(StaffService service, HotelWorkspaces hotels, AuthService auth) {
        this.hotels = hotels;
        this.auth = auth;
        this.service = service;
    }
    private <T> ResponseEntity<T> ok(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value);
    }
    @GetMapping("/staff") public ResponseEntity<List<Staff>> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q, @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(hotels.run(jwt, who -> service.list(who, q, active, limit, offset)));
    }
    @PostMapping("/staff") public ResponseEntity<Staff> create(@AuthenticationPrincipal Jwt jwt, @RequestBody Create in) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(hotels.run(jwt, who -> service.create(who, in)));
    }
    @PutMapping("/staff/{id}") public ResponseEntity<Staff> edit(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody Edit in) {
        return ok(hotels.run(jwt, who -> service.edit(who, id, in)));
    }
    @PutMapping("/staff/{id}/active") public ResponseEntity<Staff> active(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody Active in) {
        return ok(hotels.run(jwt, who -> service.active(who, id, in)));
    }
    @PostMapping("/staff/{id}/reset-password") public ResponseEntity<Staff> reset(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody Reset in) {
        return ok(hotels.run(jwt, who -> service.reset(who, id, in)));
    }
    @PostMapping("/auth/password") public ResponseEntity<Map<String, Boolean>> password(@AuthenticationPrincipal Jwt jwt, @RequestBody PasswordChange in) {
        auth.throttle(jwt.getSubject());
        return ok(hotels.run(jwt, who -> service.change(who, jwt.getClaims().get("sv"), in)));
    }
    @GetMapping("/audit") public ResponseEntity<List<Audit>> audit(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(hotels.run(jwt, who -> service.audit(who, limit, offset)));
    }
}
