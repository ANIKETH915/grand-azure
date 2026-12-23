package com.grandazure.backend.service;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.SecretKey;

/** Recognises a returning visitor for limits without storing the address. */
final class ClientKeys {
    private ClientKeys() {}

    // Never trust arbitrary X-Forwarded-For supplied by the visitor. When deployed
    // behind a proxy, configure only trusted proxy forwarding at the server.
    static byte[] of(SecretKey key, String purpose, String address) {
        String normalized = "unknown";
        if (address != null && address.length() <= 64 && (address.matches("[0-9.]+") || (address.contains(":") && address.matches("[0-9a-fA-F:.]+")))) {
            try { normalized = InetAddress.getByName(address).getHostAddress(); }
            catch (java.net.UnknownHostException ignored) { /* one shared fallback bucket */ }
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal((purpose + ":" + normalized).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) { throw new IllegalStateException("Client key unavailable"); }
    }
}
