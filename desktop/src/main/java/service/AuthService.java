package service;

import dao.AdminDao;
import model.Admin;
import utils.PasswordUtil;
import utils.SessionManager;

import java.sql.SQLException;
import java.time.LocalDateTime;

public class AuthService {

    private static final int REMEMBER_DAYS = 30;
    private static final int MAX_FAILED_ATTEMPTS = 10;
    private static final long LOCK_WINDOW_NANOS = 60_000_000_000L;

    private final AdminDao adminDao = new AdminDao();
    private final java.util.Map<String, long[]> failedAttempts = new java.util.LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, long[]> eldest) {
            return size() > 256;
        }
    };

    private synchronized boolean isRateLimited(String key) {
        long now = System.nanoTime();
        long[] entry = failedAttempts.get(key);
        if (entry == null || now - entry[0] >= LOCK_WINDOW_NANOS) {
            return false;
        }
        return entry[1] >= MAX_FAILED_ATTEMPTS;
    }

    private synchronized void recordFailure(String key) {
        long now = System.nanoTime();
        long[] entry = failedAttempts.get(key);
        if (entry == null || now - entry[0] >= LOCK_WINDOW_NANOS) {
            failedAttempts.put(key, new long[]{now, 1});
        } else {
            entry[1]++;
        }
    }

    private synchronized void clearFailures(String key) {
        failedAttempts.remove(key);
    }

    public Admin login(String username, String password) throws SQLException {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return null;
        }
        String normalized = username.trim().toLowerCase(java.util.Locale.ROOT);
        if (isRateLimited(normalized)) {
            throw new IllegalStateException("Too many failed attempts. Wait 60 seconds and try again.");
        }
        Admin admin = adminDao.findByUsername(username.trim());
        if (admin == null || !admin.isActive()
                || !PasswordUtil.verify(password, admin.getSalt(), admin.getPasswordHash())) {
            recordFailure(normalized);
            return null;
        }
        clearFailures(normalized);
        if (PasswordUtil.needsRehash(admin.getPasswordHash())) {
            String upgraded = PasswordUtil.hashPassword(password, admin.getSalt());
            adminDao.updatePassword(admin.getAdminId(), upgraded, admin.getSalt());
            admin.setPasswordHash(upgraded);
        }
        adminDao.updateLastLogin(admin.getAdminId());
        admin.setLastLogin(LocalDateTime.now());
        SessionManager.setCurrentAdmin(admin);
        return admin;
    }

    public void logout() throws SQLException {
        Admin admin = SessionManager.getCurrentAdmin();
        if (admin != null) {
            disableRememberMe(admin.getAdminId());
        }
        SessionManager.clear();
    }

    public Admin tryRememberMe() throws SQLException {
        String token = SessionManager.loadRememberToken();
        if (token == null || token.isBlank()) {
            return null;
        }
        String tokenHash = PasswordUtil.sha256(token);
        Admin admin = adminDao.findByRememberTokenHash(tokenHash);
        if (admin == null || !admin.isActive()
                || admin.getRememberTokenExpires() == null
                || !LocalDateTime.now().isBefore(admin.getRememberTokenExpires())) {
            if (admin != null) {
                adminDao.clearRememberToken(admin.getAdminId());
            }
            SessionManager.clearRememberToken();
            return null;
        }
        adminDao.updateLastLogin(admin.getAdminId());
        admin.setLastLogin(LocalDateTime.now());
        SessionManager.setCurrentAdmin(admin);
        return admin;
    }

    public void enableRememberMe(int adminId) throws SQLException {
        String token = PasswordUtil.generateToken();
        String tokenHash = PasswordUtil.sha256(token);
        LocalDateTime expires = LocalDateTime.now().plusDays(REMEMBER_DAYS);
        adminDao.updateRememberToken(adminId, tokenHash, expires);
        SessionManager.saveRememberToken(token);
    }

    public void disableRememberMe(int adminId) throws SQLException {
        adminDao.clearRememberToken(adminId);
        SessionManager.clearRememberToken();
    }

    public boolean resetPassword(String username, String securityAnswer, String newPassword) throws SQLException {
        if (username == null || username.isBlank() || securityAnswer == null || securityAnswer.isBlank()
                || newPassword == null || newPassword.isBlank()) {
            return false;
        }
        if (newPassword.length() < 8) {
            throw new IllegalStateException("New password must be at least 8 characters.");
        }
        String normalized = "reset:" + username.trim().toLowerCase(java.util.Locale.ROOT);
        if (isRateLimited(normalized)) {
            throw new IllegalStateException("Too many failed attempts. Wait 60 seconds and try again.");
        }
        Admin admin = adminDao.findByUsername(username.trim());
        if (admin == null || !admin.isActive()) {
            recordFailure(normalized);
            return false;
        }
        String trimmedAnswer = securityAnswer.trim();
        if (PasswordUtil.verify("azure", admin.getSalt(), admin.getSecurityAnswerHash())) {
            throw new IllegalStateException(
                    "Unattended password reset is disabled for accounts using the default security answer.");
        }
        if (!PasswordUtil.verify(trimmedAnswer, admin.getSalt(), admin.getSecurityAnswerHash())) {
            recordFailure(normalized);
            return false;
        }
        clearFailures(normalized);
        String newSalt = PasswordUtil.generateSalt();
        String passwordHash = PasswordUtil.hashPassword(newPassword, newSalt);
        String answerHash = PasswordUtil.hashPassword(trimmedAnswer, newSalt);
        adminDao.updateCredentials(admin.getAdminId(), passwordHash, answerHash, newSalt);
        return true;
    }

    public boolean isDefaultSecurityAnswer(Admin admin) {
        return admin != null && PasswordUtil.verify("azure", admin.getSalt(), admin.getSecurityAnswerHash());
    }

    public void updateSecurityAnswer(int adminId, String newSecurityAnswer, Admin admin) throws SQLException {
        if (newSecurityAnswer == null || newSecurityAnswer.trim().length() < 4
                || "azure".equalsIgnoreCase(newSecurityAnswer.trim())) {
            throw new IllegalArgumentException("Choose a distinct security answer of at least 4 characters.");
        }
        String hash = PasswordUtil.hashPassword(newSecurityAnswer.trim(), admin.getSalt());
        adminDao.updateSecurityAnswer(adminId, hash);
        admin.setSecurityAnswerHash(hash);
    }

    public boolean hasAdmins() throws SQLException {
        return adminDao.hasAdmins();
    }

    public void registerAdmin(String username, String password, String fullName, String securityAnswer) throws SQLException {
        if (adminDao.hasAdmins()) {
            throw new IllegalStateException("An administrator account already exists.");
        }
        if (securityAnswer == null || securityAnswer.trim().length() < 4
                || "azure".equalsIgnoreCase(securityAnswer.trim())) {
            throw new IllegalArgumentException("Choose a distinct security answer of at least 4 characters.");
        }
        String salt = PasswordUtil.generateSalt();
        String passwordHash = PasswordUtil.hashPassword(password, salt);
        String answerHash = PasswordUtil.hashPassword(securityAnswer.trim(), salt);
        adminDao.register(username, passwordHash, salt, fullName, answerHash);
    }
}
