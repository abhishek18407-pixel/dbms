package util;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Centralized JDBC connection utility loading credentials from db.properties.
 */
public final class DBConnection {

    private static final String PROPERTIES_FILE = "db.properties";
    private static String driver;
    private static String url;
    private static String username;
    private static String password;

    static {
        loadConfiguration();
    }

    private DBConnection() {
    }

    private static void loadConfiguration() {
        Properties props = new Properties();
        try (InputStream input = DBConnection.class.getClassLoader().getResourceAsStream(PROPERTIES_FILE)) {
            if (input == null) {
                throw new IllegalStateException("Configuration file '" + PROPERTIES_FILE + "' not found on classpath.");
            }
            props.load(input);
            driver = System.getProperty("db.driver", props.getProperty("db.driver", "com.mysql.cj.jdbc.Driver"));
            url = System.getProperty("db.url", props.getProperty("db.url"));
            username = System.getProperty("db.username", props.getProperty("db.username"));
            password = System.getProperty("db.password", props.getProperty("db.password"));

            Class.forName(driver);
        } catch (IOException | ClassNotFoundException ex) {
            throw new ExceptionInInitializerError("Failed to initialize database configuration: " + ex.getMessage());
        }
    }

    /**
     * Opens and returns a new JDBC Connection to the railway_reservation MySQL database.
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    /**
     * Tests whether the database connection can be established cleanly.
     */
    public static boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn != null && !conn.isClosed();
        } catch (SQLException ex) {
            return false;
        }
    }

    public static void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
            }
        }
    }

    public static void resetAutoCommitQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }
    }
}
