package dao;

import database.DatabaseConnection;
import model.Admin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

public class AdminDao {

    public Admin findByUsername(String username) throws SQLException {
        String sql = "SELECT admin_id, username, password_hash, salt, full_name, security_answer_hash, "
                + "remember_token_hash, remember_token_expires, is_active, last_login "
                + "FROM admins WHERE username = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public Admin findByRememberTokenHash(String tokenHash) throws SQLException {
        String sql = "SELECT admin_id, username, password_hash, salt, full_name, security_answer_hash, "
                + "remember_token_hash, remember_token_expires, is_active, last_login "
                + "FROM admins WHERE remember_token_hash = ? AND is_active = 1 "
                + "AND remember_token_expires IS NOT NULL AND remember_token_expires > datetime('now', 'localtime')";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tokenHash);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public void updateLastLogin(int adminId) throws SQLException {
        String sql = "UPDATE admins SET last_login = datetime('now', 'localtime') WHERE admin_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, adminId);
            ps.executeUpdate();
        }
    }

    public void updatePassword(int adminId, String passwordHash, String salt) throws SQLException {
        String sql = "UPDATE admins SET password_hash = ?, salt = ?, "
                + "remember_token_hash = NULL, remember_token_expires = NULL WHERE admin_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setString(2, salt);
            ps.setInt(3, adminId);
            ps.executeUpdate();
        }
    }

    public void updateCredentials(int adminId, String passwordHash, String securityAnswerHash, String salt)
            throws SQLException {
        String sql = "UPDATE admins SET password_hash = ?, security_answer_hash = ?, salt = ?, "
                + "remember_token_hash = NULL, remember_token_expires = NULL WHERE admin_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setString(2, securityAnswerHash);
            ps.setString(3, salt);
            ps.setInt(4, adminId);
            ps.executeUpdate();
        }
    }

    private static final java.time.format.DateTimeFormatter SQLITE_DT =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public void updateRememberToken(int adminId, String tokenHash, LocalDateTime expires) throws SQLException {
        String sql = "UPDATE admins SET remember_token_hash = ?, remember_token_expires = ? WHERE admin_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tokenHash);
            ps.setString(2, expires.format(SQLITE_DT));
            ps.setInt(3, adminId);
            ps.executeUpdate();
        }
    }

    public void clearRememberToken(int adminId) throws SQLException {
        String sql = "UPDATE admins SET remember_token_hash = NULL, remember_token_expires = NULL WHERE admin_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, adminId);
            ps.executeUpdate();
        }
    }

    public void updateSecurityAnswer(int adminId, String securityAnswerHash) throws SQLException {
        String sql = "UPDATE admins SET security_answer_hash = ? WHERE admin_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, securityAnswerHash);
            ps.setInt(2, adminId);
            ps.executeUpdate();
        }
    }

    public boolean hasAdmins() throws SQLException {
        String sql = "SELECT COUNT(*) FROM admins";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1) > 0;
            }
        }
        return false;
    }

    public void register(String username, String passwordHash, String salt, String fullName, String securityAnswerHash) throws SQLException {
        String sql = "INSERT INTO admins (username, password_hash, salt, full_name, security_answer_hash) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, salt);
            ps.setString(4, fullName);
            ps.setString(5, securityAnswerHash);
            ps.executeUpdate();
        }
    }

    private Admin mapRow(ResultSet rs) throws SQLException {
        Admin admin = new Admin();
        admin.setAdminId(rs.getInt("admin_id"));
        admin.setUsername(rs.getString("username"));
        admin.setPasswordHash(rs.getString("password_hash"));
        admin.setSalt(rs.getString("salt"));
        admin.setFullName(rs.getString("full_name"));
        admin.setSecurityAnswerHash(rs.getString("security_answer_hash"));
        admin.setRememberTokenHash(rs.getString("remember_token_hash"));
        admin.setRememberTokenExpires(readDateTime(rs, "remember_token_expires"));
        admin.setActive(rs.getBoolean("is_active"));
        admin.setLastLogin(readDateTime(rs, "last_login"));
        return admin;
    }

    private static LocalDateTime readDateTime(ResultSet rs, String col) throws SQLException {
        String text = rs.getString(col);
        if (text == null || text.isBlank()) {
            return null;
        }
        String clean = text.trim();
        try {
            return LocalDateTime.parse(clean.replace(' ', 'T'));
        } catch (RuntimeException ignored) {
            Timestamp ts = rs.getTimestamp(col);
            return ts == null ? null : ts.toLocalDateTime();
        }
    }
}
