package controller;

import com.google.gson.JsonObject;
import model.User;
import service.AuthService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

/**
 * Dedicated Servlet for Administrator authentication enforcing ADMIN role checks.
 */
public class AdminAuthServlet extends HttpServlet {

    private final AuthService authService = new AuthService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            String email = (body.has("email") && !body.get("email").isJsonNull())
                    ? body.get("email").getAsString()
                    : (body.has("username") && !body.get("username").isJsonNull() ? body.get("username").getAsString() : null);
            String password = (body.has("password") && !body.get("password").isJsonNull())
                    ? body.get("password").getAsString()
                    : null;

            User user = authService.login(email, password);
            if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN,
                        "Access denied: Only administrator accounts can log in here.");
                return;
            }

            SessionHelper.createSession(req, user);
            JsonUtil.writeSuccess(resp, "Administrator login successful.", user);
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Login error: " + ex.getMessage());
        }
    }
}
