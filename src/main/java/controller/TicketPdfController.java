package controller;

import model.BookingDetails;
import service.BookingService;
import service.TicketPdfService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

/**
 * Servlet controller generating downloadable OpenPDF e-tickets for authorized confirmed bookings.
 */
public class TicketPdfController extends HttpServlet {

    private final BookingService bookingService = new BookingService();
    private final TicketPdfService pdfService = new TicketPdfService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        try {
            String idParam = req.getParameter("bookingId");
            String pnrParam = req.getParameter("pnr");
            BookingDetails booking;

            if (idParam != null && !idParam.isBlank()) {
                booking = bookingService.getById(Integer.parseInt(idParam));
            } else if (pnrParam != null && !pnrParam.isBlank()) {
                booking = bookingService.getByPnr(pnrParam);
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "bookingId or pnr is required.");
                return;
            }

            if (booking == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Booking not found.");
                return;
            }
            if (!SessionHelper.isAdmin(req) && booking.getUserId() != userId) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "You are not authorized to download this ticket.");
                return;
            }
            if (!"CONFIRMED".equalsIgnoreCase(booking.getBookingStatus())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "E-ticket PDF is available only for CONFIRMED bookings.");
                return;
            }

            byte[] pdfBytes = pdfService.generateTicketPdf(booking);
            resp.setStatus(HttpServletResponse.SC_OK);
            resp.setContentType("application/pdf");
            resp.setHeader("Content-Disposition", "attachment; filename=\"e-ticket-" + booking.getPnr() + ".pdf\"");
            resp.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
            resp.setContentLength(pdfBytes.length);
            resp.getOutputStream().write(pdfBytes);
        } catch (NumberFormatException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid bookingId.");
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
        }
    }
}
