import dao.UserDAO;
import model.User;
import org.junit.Before;
import org.junit.Test;
import service.AuthService;
import util.PasswordUtil;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Step 3 unit test suite covering registration, duplicate email check,
 * BCrypt login verification, incorrect password, empty fields, and password mismatch.
 */
public class AuthModuleTest {

    private AuthService authService;

    /**
     * In-memory UserDAO stub so unit tests verify AuthService business rules deterministically.
     */
    private static class InMemoryUserDAO extends UserDAO {
        private final Map<String, User> byEmail = new HashMap<>();
        private final Map<Integer, User> byId = new HashMap<>();
        private int seq = 1;

        @Override
        public boolean existsByEmail(String email) {
            return byEmail.containsKey(email.trim().toLowerCase());
        }

        @Override
        public boolean existsByPhone(String phone) {
            return byEmail.values().stream().anyMatch(u -> u.getPhone().equals(phone.trim()));
        }

        @Override
        public User registerUser(User user) {
            user.setUserId(seq++);
            user.setCreatedAt(new Timestamp(System.currentTimeMillis()));
            byEmail.put(user.getEmail(), user);
            byId.put(user.getUserId(), user);
            return user;
        }

        @Override
        public User findByEmail(String email) {
            return byEmail.get(email.trim().toLowerCase());
        }

        @Override
        public User findById(int userId) {
            return byId.get(userId);
        }
    }

    @Before
    public void setUp() {
        authService = new AuthService(new InMemoryUserDAO());
    }

    @Test
    public void testSuccessfulRegistrationHashesPassword() throws SQLException {
        User u = authService.register("Arjun Verma", "arjun@example.com", "9876543210", "Pass@123", "Pass@123");
        assertNotNull(u);
        assertEquals("arjun@example.com", u.getEmail());
        assertEquals("USER", u.getRole());
        assertNotEquals("Pass@123", u.getPassword());
        assertTrue(PasswordUtil.verifyPassword("Pass@123", u.getPassword()));
    }

    @Test(expected = IllegalStateException.class)
    public void testDuplicateEmailRegistrationRejected() throws SQLException {
        authService.register("Arjun Verma", "arjun@example.com", "9876543210", "Pass@123", "Pass@123");
        authService.register("Another User", "arjun@example.com", "9876543211", "Pass@123", "Pass@123");
    }

    @Test
    public void testSuccessfulLogin() throws SQLException {
        authService.register("Priya Nair", "priya@example.com", "9876500001", "Secret@99", "Secret@99");
        User loggedIn = authService.login("priya@example.com", "Secret@99");
        assertNotNull(loggedIn);
        assertEquals("Priya Nair", loggedIn.getName());
    }

    @Test(expected = SecurityException.class)
    public void testIncorrectPasswordRejected() throws SQLException {
        authService.register("Priya Nair", "priya@example.com", "9876500001", "Secret@99", "Secret@99");
        authService.login("priya@example.com", "WrongPassword");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testEmptyFieldsOnRegistrationRejected() throws SQLException {
        authService.register("   ", "", "", "", "");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testEmptyFieldsOnLoginRejected() throws SQLException {
        authService.login("", "");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConfirmPasswordMismatchRejected() throws SQLException {
        authService.register("Kiran Rao", "kiran@example.com", "9876500002", "Pass@123", "Different@123");
    }
}
