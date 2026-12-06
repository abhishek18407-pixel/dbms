package controller;

import com.google.gson.JsonObject;
import model.User;
import service.AuthService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;

public class AuthServlet extends HttpServlet {

    private final AuthService authService = new AuthService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if ("/session".equals(path)) {
            Integer userId = SessionHelper.getUserId(req);
            if (userId == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Not logged in.");
                return;
            }
            try {
                User user = authService.getActiveUser(userId);
                if (user == null) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Session user not found.");
                    return;
                }
                JsonUtil.writeSuccess(resp, "Active session", user);
            } catch (SQLException ex) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
            }
        } else {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        switch (path) {
            case "/register":
                handleRegister(req, resp);
                break;
            case "/login":
                handleLogin(req, resp);
                break;
            case "/logout":
                handleLogout(req, resp);
                break;
            default:
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/profile".equals(path)) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            return;
        }
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            User updated = authService.updateProfile(
                    userId,
                    getString(body, "name"),
                    getString(body, "phone"),
                    getString(body, "currentPassword"),
                    getString(body, "newPassword")
            );
            HttpSession session = req.getSession(false);
            if (session != null && updated != null) {
                session.setAttribute(SessionHelper.ATTR_USER_NAME, updated.getName());
            }
            JsonUtil.writeSuccess(resp, "Profile updated successfully.", updated);
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Phone number is already registered with another account.");
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Failed to update profile: " + ex.getMessage());
            }
        }
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            User created = authService.register(
                    getString(body, "name"),
                    getString(body, "email"),
                    getString(body, "phone"),
                    getString(body, "password"),
                    getString(body, "confirmPassword")
            );
            SessionHelper.createSession(req, created);
            JsonUtil.writeSuccess(resp, "Registration successful. Welcome aboard!", created);
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (IllegalStateException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Registration error: " + ex.getMessage());
        }
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            User user = authService.login(getString(body, "email"), getString(body, "password"));
            SessionHelper.createSession(req, user);
            JsonUtil.writeSuccess(resp, "Login successful.", user);
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Login error: " + ex.getMessage());
        }
    }

    private void handleLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        JsonUtil.writeSuccess(resp, "Logged out successfully.", null);
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
