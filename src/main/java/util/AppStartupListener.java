package util;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

/**
 * Ensures seeded sample accounts have cryptographically valid jBCrypt hashes
 * on first application startup without overwriting user-updated passwords.
 */
public class AppStartupListener implements ServletContextListener {

    private static final String PLACEHOLDER_ADMIN_HASH = "$2a$10$8K1p/a0dL1LXMw0v8pE4GuC.N/x0kI2i8E2S2N1H0H8jC2kH1vQ2K";
    private static final String PLACEHOLDER_USER_HASH = "$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5L2F0x6L6R6M7bF9L3M2N8X1pY2W2";

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        ensureSeededPasswords();
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
    }

    public static void ensureSeededPasswords() {
        Map<String, String> seedPasswords = Map.of(
                "admin@railreserve.in", "Admin@123",
                "rahul@example.com", "User@123",
                "priya@example.com", "User@123",
                "ananya@example.com", "User@123",
                "vikram@example.com", "User@123"
        );

        String selectSql = "SELECT user_id, password FROM users WHERE email = ?";
        String updateSql = "UPDATE users SET password = ? WHERE user_id = ?";

        try (Connection conn = DBConnection.getConnection()) {
            for (Map.Entry<String, String> entry : seedPasswords.entrySet()) {
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setString(1, entry.getKey());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            int userId = rs.getInt("user_id");
                            String currentHash = rs.getString("password");
                            if (PLACEHOLDER_ADMIN_HASH.equals(currentHash) || PLACEHOLDER_USER_HASH.equals(currentHash)) {
                                String realHash = PasswordUtil.hashPassword(entry.getValue());
                                try (PreparedStatement ups = conn.prepareStatement(updateSql)) {
                                    ups.setString(1, realHash);
                                    ups.setInt(2, userId);
                                    ups.executeUpdate();
                                }
                            }
                        }
                    }
                }
            }
        } catch (SQLException ex) {
            System.err.println("[RailReserve] Warning during startup seed check: " + ex.getMessage());
        }
    }
}
