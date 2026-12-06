package controller;

import com.google.gson.JsonObject;
import service.PaymentService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

/**
 * Servlet controller for simulated payment processing and user payment history.
 */
public class PaymentController extends HttpServlet {

    private final PaymentService paymentService = new PaymentService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if ("/my".equals(path) || path.isEmpty() || "/".equals(path)) {
            try {
                JsonUtil.writeSuccess(resp, "Payment history retrieved", paymentService.getUserPaymentHistory(userId));
            } catch (SQLException ex) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
            }
        } else {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            int bookingId = body.get("bookingId").getAsInt();
            String paymentMethod = getString(body, "paymentMethod");
            String outcome = getString(body, "outcome");

            // Reject sensitive credential fields if ever supplied
            if (body.has("cardNumber") || body.has("cvv") || body.has("upiPin") || body.has("bankPassword")) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Real card numbers, CVVs, UPI PINs, and banking passwords must never be submitted.");
                return;
            }

            Map<String, Object> result = paymentService.processSimulatedPayment(
                    bookingId, userId, SessionHelper.isAdmin(req), paymentMethod, outcome);
            JsonUtil.writeSuccess(resp, "Simulated payment processed.", result);
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, ex.getMessage());
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (IllegalStateException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Payment processing error: " + ex.getMessage());
        } catch (Exception ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid payment payload.");
        }
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
