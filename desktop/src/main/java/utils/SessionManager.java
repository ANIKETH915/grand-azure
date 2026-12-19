package utils;

import model.Admin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class SessionManager {
    private static Admin currentAdmin;
    private static final String TOKEN_PREFIX = "v1:";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private SessionManager() {
    }

    private static Path storeDir() {
        return Paths.get(System.getProperty("user.home"), ".hotel-reservation");
    }

    private static Path rememberFile() {
        return storeDir().resolve("remember.token");
    }

    private static Path rememberKeyFile() {
        return storeDir().resolve("remember.key");
    }

    public static void setCurrentAdmin(Admin admin) {
        currentAdmin = admin;
    }

    public static Admin getCurrentAdmin() {
        return currentAdmin;
    }

    public static void clear() {
        currentAdmin = null;
    }

    private static void restrictToOwner(Path path) throws IOException {
        if (Files.getFileAttributeView(path, PosixFileAttributeView.class) != null) {
            Set<PosixFilePermission> perms = EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE
            );
            if (Files.isDirectory(path)) {
                perms.add(PosixFilePermission.OWNER_EXECUTE);
            }
            Files.setPosixFilePermissions(path, perms);
            return;
        }
        AclFileAttributeView aclView = Files.getFileAttributeView(path, AclFileAttributeView.class);
        FileOwnerAttributeView ownerView = Files.getFileAttributeView(path, FileOwnerAttributeView.class);
        if (aclView != null && ownerView != null) {
            UserPrincipal owner = ownerView.getOwner();
            AclEntry entry = AclEntry.newBuilder()
                    .setType(AclEntryType.ALLOW)
                    .setPrincipal(owner)
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                    .build();
            aclView.setAcl(List.of(entry));
        }
    }

    private static byte[] loadOrCreateKey() throws IOException {
        Path keyPath = rememberKeyFile();
        if (Files.exists(keyPath)) {
            byte[] existing = Files.readAllBytes(keyPath);
            if (existing.length == 32) {
                return existing;
            }
        }
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        Files.write(keyPath, key);
        restrictToOwner(keyPath);
        return key;
    }

    public static void saveRememberToken(String token) {
        if (token == null || token.isBlank()) {
            clearRememberToken();
            return;
        }
        try {
            Path dir = storeDir();
            Files.createDirectories(dir);
            restrictToOwner(dir);
            byte[] key = loadOrCreateKey();
            byte[] iv = new byte[GCM_IV_BYTES];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ct = cipher.doFinal(token.trim().getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(ct, 0, payload, iv.length, ct.length);
            Path tokenFile = rememberFile();
            Files.writeString(tokenFile, TOKEN_PREFIX + Base64.getEncoder().encodeToString(payload), StandardCharsets.UTF_8);
            restrictToOwner(tokenFile);
        } catch (Exception ignored) {
            // Skip persisting remember-me token if local storage is unavailable.
        }
    }

    public static String loadRememberToken() {
        Path tokenFile = rememberFile();
        if (!Files.exists(tokenFile)) {
            return null;
        }
        try {
            String raw = Files.readString(tokenFile, StandardCharsets.UTF_8).trim();
            if (!raw.startsWith(TOKEN_PREFIX)) {
                // Reject and remove unencrypted legacy token files.
                clearRememberToken();
                return null;
            }
            Path keyPath = rememberKeyFile();
            if (!Files.exists(keyPath)) {
                clearRememberToken();
                return null;
            }
            byte[] key = Files.readAllBytes(keyPath);
            if (key.length != 32) {
                clearRememberToken();
                return null;
            }
            byte[] payload = Base64.getDecoder().decode(raw.substring(TOKEN_PREFIX.length()));
            if (payload.length <= GCM_IV_BYTES) {
                clearRememberToken();
                return null;
            }
            byte[] iv = new byte[GCM_IV_BYTES];
            byte[] ct = new byte[payload.length - GCM_IV_BYTES];
            System.arraycopy(payload, 0, iv, 0, GCM_IV_BYTES);
            System.arraycopy(payload, GCM_IV_BYTES, ct, 0, ct.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception e) {
            clearRememberToken();
            return null;
        }
    }

    public static void clearRememberToken() {
        try {
            Files.deleteIfExists(rememberFile());
            Files.deleteIfExists(rememberKeyFile());
        } catch (Exception ignored) {
            // ignore
        }
    }
}
