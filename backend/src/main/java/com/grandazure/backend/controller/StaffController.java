package com.grandazure.backend.controller;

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
    public StaffController(StaffService service) {
        this.service = service;
    }
    private <T> ResponseEntity<T> ok(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value);
    }
    @GetMapping("/staff") public ResponseEntity<List<Staff>> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(service.list(jwt, limit, offset));
    }
    @PostMapping("/staff") public ResponseEntity<Staff> create(@AuthenticationPrincipal Jwt jwt, @RequestBody Create in) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.create(jwt, in));
    }
    @PutMapping("/staff/{id}") public ResponseEntity<Staff> edit(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody Edit in) {
        return ok(service.edit(jwt, id, in));
    }
    @PutMapping("/staff/{id}/active") public ResponseEntity<Staff> active(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody Active in) {
        return ok(service.active(jwt, id, in));
    }
    @PostMapping("/staff/{id}/reset-password") public ResponseEntity<Staff> reset(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody Reset in) {
        return ok(service.reset(jwt, id, in));
    }
    @PostMapping("/auth/password") public ResponseEntity<Map<String, Boolean>> password(@AuthenticationPrincipal Jwt jwt, @RequestBody PasswordChange in) {
        return ok(service.change(jwt, in));
    }
    @GetMapping("/audit") public ResponseEntity<List<Audit>> audit(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(service.audit(jwt, limit, offset));
    }
}
