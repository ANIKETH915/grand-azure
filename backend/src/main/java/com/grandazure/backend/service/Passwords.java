package com.grandazure.backend.service;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The one rule for passwords. BCrypt reads only the first 72 bytes, so longer ones are refused, not cut. */
final class Passwords {
    private Passwords() {}

    static boolean readable(String p) {
        return p != null && p.length() <= 72 && p.getBytes(StandardCharsets.UTF_8).length <= 72 && p.codePoints().noneMatch(Character::isISOControl);
    }

    static String chosen(String p) {
        if (!readable(p) || p.isBlank() || p.codePointCount(0, p.length()) < 12)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The password must have at least 12 characters and at most 72 bytes.");
        if (p.codePoints().distinct().count() < 5)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This password is too easy to guess. Use more different characters.");
        return p;
    }
}
