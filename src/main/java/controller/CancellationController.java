package controller;

import com.google.gson.JsonObject;
import model.BookingDetails;
import service.CancellationService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

/**
 * Servlet controller for cancellation eligibility preview, atomic ticket cancellation,
 * and simulated refund processing/retry.
 */
public class CancellationController extends HttpServlet {

    private final CancellationService cancellationService = new CancellationService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!path.isEmpty() && !"/".equals(path) && !"/eligibility".equals(path)) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            return;
        }

        try {
            int bookingId = Integer.parseInt(req.getParameter("bookingId"));
            Map<String, Object> eligibility = cancellationService.checkEligibility(
                    bookingId, userId, SessionHelper.isAdmin(req));
            JsonUtil.writeSuccess(resp, "Cancellation eligibility checked", eligibility);
        } catch (NumberFormatException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid numeric bookingId is required.");
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, ex.getMessage());
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            int bookingId = body.get("bookingId").getAsInt();
            String refundOutcome = getString(body, "refundOutcome");

            if ("/retry-refund".equals(path)) {
                BookingDetails updated = cancellationService.retryRefund(
                        bookingId, userId, SessionHelper.isAdmin(req), refundOutcome);
                JsonUtil.writeSuccess(resp, "Refund status updated.", updated);
                return;
            }

            String reason = getString(body, "reason");
            BookingDetails cancelled = cancellationService.cancelBooking(
                    bookingId, userId, SessionHelper.isAdmin(req), reason, refundOutcome);
            JsonUtil.writeSuccess(resp, "Booking cancelled successfully and seats restored.", cancelled);
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, ex.getMessage());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Cancellation failed: " + ex.getMessage());
        } catch (Exception ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid cancellation payload.");
        }
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
