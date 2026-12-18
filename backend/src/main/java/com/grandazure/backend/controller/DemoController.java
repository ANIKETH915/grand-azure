package com.grandazure.backend.controller;

import com.grandazure.backend.service.DemoSessions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("postgres")
@RequestMapping("/api/v1/demo")
public class DemoController {
    private final DemoSessions demos;
    public DemoController(DemoSessions demos) { this.demos=demos; }
    public record Start(String role) {}
    @PostMapping(value="/session",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<DemoSessions.SessionResult> start(@RequestBody Start input,HttpServletRequest request) {
        if(input==null) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(demos.start(input.role(),request.getRemoteAddr()));
    }
    @GetMapping("/me")
    public ResponseEntity<DemoSessions.SessionInfo> me(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(demos.me(jwt));
    }
    @DeleteMapping("/session")
    public ResponseEntity<Void> end(@AuthenticationPrincipal Jwt jwt) {
        demos.end(jwt);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
