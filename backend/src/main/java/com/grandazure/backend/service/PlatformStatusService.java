package com.grandazure.backend.service;

import com.grandazure.backend.dto.PlatformStatus;
import org.springframework.stereotype.Service;

@Service
public class PlatformStatusService {
    public PlatformStatus status() {
        return new PlatformStatus("Grand Azure", "v1", "UP");
    }
}
