package com.grandazure.backend.controller;

import com.grandazure.backend.service.HotelWorkspaces;
import com.grandazure.backend.service.OperationsService;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("postgres") @RequestMapping("/api/v1/operations")
public class OperationsController {
    public static Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((k, v) -> out.put(k, v instanceof java.sql.Date d ? d.toLocalDate().toString() : v instanceof java.sql.Timestamp t ? t.toInstant().atZone(java.time.ZoneId.of("Asia/Kolkata")).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss 'IST'")) : v instanceof java.time.LocalDate d ? d.toString() : v));
        return out;
    }
    private final OperationsService service;
    private final HotelWorkspaces hotels;
    public OperationsController(OperationsService service, HotelWorkspaces hotels) {
        this.hotels = hotels;
        this.service = service;
    }
    @GetMapping("/{view}") public ResponseEntity<List<Map<String, Object>>> read(@AuthenticationPrincipal Jwt jwt, @PathVariable String view, @RequestParam Map<String, String> params) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(hotels.read(jwt, who -> service.read(who, view, params)).stream().map(OperationsController::normalize).toList());
    }
    @PostMapping("/{action}") public ResponseEntity<Map<String, Object>> write(@AuthenticationPrincipal Jwt jwt, @PathVariable String action, @RequestBody Map<String, String> params) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(hotels.run(jwt, who -> service.write(who, action, params)));
    }
    @GetMapping("/invoice/{id}") public ResponseEntity<Map<String, Object>> pdf(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(hotels.read(jwt, who -> service.invoicePdf(who, id)));
    }
}
