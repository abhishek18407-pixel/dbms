package service;

import dao.UserDAO;
import model.User;
import util.PasswordUtil;
import util.ValidationUtil;

import java.sql.SQLException;

/**
 * Business logic layer for user registration, BCrypt authentication, and profile updates.
 */
public class AuthService {

    private final UserDAO userDAO;

    public AuthService() {
        this(new UserDAO());
    }

    public AuthService(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public User register(String name, String email, String phone, String password, String confirmPassword)
            throws SQLException {
        if (ValidationUtil.isBlank(name) || name.trim().length() < 2) {
            throw new IllegalArgumentException("Full name must be at least 2 characters.");
        }
        if (!ValidationUtil.isValidEmail(email)) {
            throw new IllegalArgumentException("Please enter a valid email address.");
        }
        if (!ValidationUtil.isValidPhone(phone)) {
            throw new IllegalArgumentException("Phone number must be 10 to 15 digits.");
        }
        if (!ValidationUtil.isValidPassword(password)) {
            throw new IllegalArgumentException("Password must be at least 6 characters.");
        }
        if (confirmPassword != null && !password.equals(confirmPassword)) {
            throw new IllegalArgumentException("Password and confirm password do not match.");
        }

        if (userDAO.existsByEmail(email)) {
            throw new IllegalStateException("An account with this email already exists.");
        }
        if (userDAO.existsByPhone(phone)) {
            throw new IllegalStateException("An account with this phone number already exists.");
        }

        User user = new User();
        user.setName(name.trim());
        user.setEmail(email.trim().toLowerCase());
        user.setPhone(phone.trim());
        user.setPassword(PasswordUtil.hashPassword(password));
        user.setRole("USER");

        return userDAO.registerUser(user);
    }

    public User login(String email, String password) throws SQLException {
        if (ValidationUtil.isBlank(email) || ValidationUtil.isBlank(password)) {
            throw new IllegalArgumentException("Email and password are required.");
        }
        if (!ValidationUtil.isValidEmail(email)) {
            throw new IllegalArgumentException("Please enter a valid email address.");
        }

        User user = userDAO.findByEmail(email);
        if (user == null || !PasswordUtil.verifyPassword(password, user.getPassword())) {
            throw new SecurityException("Invalid email or password.");
        }
        return user;
    }

    public User getActiveUser(int userId) throws SQLException {
        return userDAO.findById(userId);
    }

    public User updateProfile(int userId, String name, String phone, String currentPassword, String newPassword)
            throws SQLException {
        if (ValidationUtil.isBlank(name) || name.trim().length() < 2) {
            throw new IllegalArgumentException("Full name must be at least 2 characters.");
        }
        if (!ValidationUtil.isValidPhone(phone)) {
            throw new IllegalArgumentException("Valid 10 to 15 digit phone number is required.");
        }

        userDAO.updateProfile(userId, name, phone);

        if (!ValidationUtil.isBlank(newPassword)) {
            if (!ValidationUtil.isValidPassword(newPassword)) {
                throw new IllegalArgumentException("New password must be at least 6 characters.");
            }
            User existing = userDAO.findById(userId);
            if (existing == null || !PasswordUtil.verifyPassword(currentPassword, existing.getPassword())) {
                throw new IllegalArgumentException("Current password is incorrect.");
            }
            userDAO.updatePassword(userId, PasswordUtil.hashPassword(newPassword));
        }
        return userDAO.findById(userId);
    }
}
