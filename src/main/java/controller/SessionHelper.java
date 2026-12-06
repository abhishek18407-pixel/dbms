package controller;

import model.User;
import util.JsonUtil;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

/**
 * Helper for session-based authentication and role-based authorization in Servlets.
 */
public final class SessionHelper {

    public static final String ATTR_USER_ID = "userId";
    public static final String ATTR_USER_NAME = "userName";
    public static final String ATTR_USER_EMAIL = "userEmail";
    public static final String ATTR_USER_ROLE = "userRole";

    private SessionHelper() {}

    public static void createSession(HttpServletRequest req, User user) {
        HttpSession old = req.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession session = req.getSession(true);
        session.setMaxInactiveInterval(30 * 60);
        session.setAttribute(ATTR_USER_ID, user.getUserId());
        session.setAttribute(ATTR_USER_NAME, user.getName());
        session.setAttribute(ATTR_USER_EMAIL, user.getEmail());
        session.setAttribute(ATTR_USER_ROLE, user.getRole());
    }

    public static Integer getUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) return null;
        Object val = session.getAttribute(ATTR_USER_ID);
        return (val instanceof Integer) ? (Integer) val : null;
    }

    public static String getUserRole(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) return null;
        Object val = session.getAttribute(ATTR_USER_ROLE);
        return val != null ? val.toString() : null;
    }

    public static boolean isAdmin(HttpServletRequest req) {
        return "ADMIN".equalsIgnoreCase(getUserRole(req));
    }

    public static Integer requireAuthenticatedUser(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = getUserId(req);
        if (userId == null) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required. Please log in.");
            return null;
        }
        return userId;
    }

    public static boolean requireAdmin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = requireAuthenticatedUser(req, resp);
        if (userId == null) {
            return false;
        }
        if (!isAdmin(req)) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Administrator privileges required.");
            return false;
        }
        return true;
    }
}
