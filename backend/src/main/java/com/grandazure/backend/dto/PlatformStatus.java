package com.grandazure.backend.dto;

/** Public, non-sensitive API contract. Does not imply database readiness. */
public record PlatformStatus(String application, String apiVersion, String status) {}
