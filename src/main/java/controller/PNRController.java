package controller;

import model.BookingDetails;
import service.PNRService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

/**
 * Servlet controller for PNR status enquiry.
 */
public class PNRController extends HttpServlet {

    private final PNRService pnrService = new PNRService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            BookingDetails details = pnrService.lookupPnr(req.getParameter("pnr"));
            JsonUtil.writeSuccess(resp, "PNR status retrieved", details);
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (IllegalStateException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
        }
    }
}
