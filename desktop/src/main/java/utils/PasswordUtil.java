package utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordUtil {
    private static final int SALT_LENGTH = 16;
    private static final int LEGACY_ITERATIONS = 65536;
    private static final int ITERATIONS = 210000;
    private static final int KEY_LENGTH = 256;
    private static final String V2_PREFIX = "v2$";

    private PasswordUtil() {
    }

    public static String generateSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hashPassword(String password, String salt) {
        return V2_PREFIX + ITERATIONS + "$" + derive(password, salt, ITERATIONS);
    }

    private static String derive(String password, String salt, int iterations) {
        PBEKeySpec spec = null;
        try {
            byte[] saltBytes = Base64.getDecoder().decode(salt);
            spec = new PBEKeySpec(password.toCharArray(), saltBytes, iterations, KEY_LENGTH);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = factory.generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to hash password", e);
        } finally {
            if (spec != null) {
                spec.clearPassword();
            }
        }
    }

    public static boolean needsRehash(String storedHash) {
        return storedHash == null || !storedHash.startsWith(V2_PREFIX);
    }

    public static boolean verify(String password, String salt, String expectedHash) {
        if (password == null || salt == null || expectedHash == null || expectedHash.isEmpty()) {
            return false;
        }
        String actual;
        String target = expectedHash;
        if (expectedHash.startsWith(V2_PREFIX)) {
            int secondDollar = expectedHash.indexOf('$', V2_PREFIX.length());
            if (secondDollar <= V2_PREFIX.length()) {
                return false;
            }
            int iterations;
            try {
                iterations = Integer.parseInt(expectedHash.substring(V2_PREFIX.length(), secondDollar));
            } catch (NumberFormatException ex) {
                return false;
            }
            if (iterations < 10000 || iterations > 2_000_000) {
                return false;
            }
            target = expectedHash.substring(secondDollar + 1);
            actual = derive(password, salt, iterations);
        } else {
            actual = derive(password, salt, LEGACY_ITERATIONS);
        }
        return MessageDigest.isEqual(
                actual.getBytes(StandardCharsets.UTF_8),
                target.getBytes(StandardCharsets.UTF_8)
        );
    }

    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String generateToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
