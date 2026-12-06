package controller;

import dao.BookingDAO;
import model.BookingDetails;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Servlet controller serving separated upcoming and completed/cancelled booking history
 * strictly for the currently authenticated user.
 */
public class BookingHistoryController extends HttpServlet {

    private final BookingDAO bookingDAO = new BookingDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        try {
            List<BookingDetails> upcoming = bookingDAO.getUserBookings(userId, true);
            List<BookingDetails> completed = bookingDAO.getCompletedOrCancelledBookings(userId);
            List<BookingDetails> all = bookingDAO.getUserBookings(userId, false);

            Map<String, Object> payload = new HashMap<>();
            payload.put("upcoming", upcoming);
            payload.put("completed", completed);
            payload.put("all", all);
            JsonUtil.writeSuccess(resp, "Booking history retrieved", payload);
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
        }
    }
}
