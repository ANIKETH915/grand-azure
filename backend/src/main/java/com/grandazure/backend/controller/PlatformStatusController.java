package com.grandazure.backend.controller;

import com.grandazure.backend.dto.PlatformStatus;
import com.grandazure.backend.service.PlatformStatusService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PlatformStatusController {
    private final PlatformStatusService service;

    public PlatformStatusController(PlatformStatusService service) {
        this.service = service;
    }

    @GetMapping(value = "/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public PlatformStatus status() {
        return service.status();
    }
}
