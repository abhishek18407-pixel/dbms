package controller;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dao.AvailabilityDAO;
import dao.TrainDAO;
import model.BookingDetails;
import model.Passenger;
import model.TrainAvailability;
import model.TrainSearchResult;
import service.BookingService;
import util.JsonUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Servlet controller handling ticket booking, live schedule/class lookup,
 * PNR retrieval, user booking history, and ticket cancellation.
 */
public class BookingController extends HttpServlet {

    private final BookingService bookingService = new BookingService();
    private final TrainDAO trainDAO = new TrainDAO();
    private final AvailabilityDAO availabilityDAO = new AvailabilityDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();

        try {
            switch (path) {
                case "/pnr": {
                    BookingDetails details = bookingService.getByPnr(req.getParameter("pnr"));
                    if (details == null) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "No booking found for this PNR.");
                        return;
                    }
                    JsonUtil.writeSuccess(resp, "PNR record found", details);
                    break;
                }
                case "/my": {
                    Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
                    if (userId == null) return;
                    boolean upcomingOnly = "true".equalsIgnoreCase(req.getParameter("upcoming"));
                    JsonUtil.writeSuccess(resp, "Bookings retrieved", bookingService.getUserBookings(userId, upcomingOnly));
                    break;
                }
                case "/by-id": {
                    Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
                    if (userId == null) return;
                    int bookingId = Integer.parseInt(req.getParameter("id"));
                    BookingDetails details = bookingService.getById(bookingId);
                    if (details == null) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Booking not found.");
                        return;
                    }
                    if (!SessionHelper.isAdmin(req) && details.getUserId() != userId) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied.");
                        return;
                    }
                    JsonUtil.writeSuccess(resp, "Booking retrieved", details);
                    break;
                }
                case "/schedule-info": {
                    int scheduleId = Integer.parseInt(req.getParameter("scheduleId"));
                    int sourceId = Integer.parseInt(req.getParameter("sourceId"));
                    int destId = Integer.parseInt(req.getParameter("destId"));

                    TrainSearchResult matched = findScheduleTrain(scheduleId, sourceId, destId);
                    if (matched == null) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Schedule or route not found.");
                        return;
                    }
                    List<TrainAvailability> availList = availabilityDAO.getAvailabilityBySchedule(
                            scheduleId, matched.getTrainId(), matched.getTrainType(),
                            matched.getScheduleStatus(), matched.getSrcStop(), matched.getDstStop());
                    Map<String, Object> payload = new HashMap<>();
                    payload.put("train", matched);
                    payload.put("classes", availList);
                    JsonUtil.writeSuccess(resp, "Schedule details retrieved", payload);
                    break;
                }
                case "/fare-preview": {
                    int scheduleId = Integer.parseInt(req.getParameter("scheduleId"));
                    int sourceId = Integer.parseInt(req.getParameter("sourceId"));
                    int destId = Integer.parseInt(req.getParameter("destId"));
                    String coachType = req.getParameter("coachType");
                    String paxParam = req.getParameter("passengerCount");
                    int paxCount = (paxParam != null && !paxParam.isBlank()) ? Integer.parseInt(paxParam) : 1;

                    Map<String, Object> preview = bookingService.previewFare(
                            scheduleId, sourceId, destId, coachType, paxCount);
                    JsonUtil.writeSuccess(resp, "Fare breakdown calculated", preview);
                    break;
                }
                default:
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            }
        } catch (NumberFormatException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid numeric parameter.");
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer userId = SessionHelper.requireAuthenticatedUser(req, resp);
        if (userId == null) return;

        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if ("/cancel".equals(path)) {
            handleCancel(req, resp, userId);
            return;
        }
        if (!path.isEmpty() && !"/".equals(path)) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            return;
        }

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            int scheduleId = body.get("scheduleId").getAsInt();
            int sourceStationId = body.get("sourceStationId").getAsInt();
            int destStationId = body.get("destinationStationId").getAsInt();
            String coachType = getString(body, "coachType");
            String paymentMethod = getString(body, "paymentMethod");
            JsonArray passArr = body.getAsJsonArray("passengers");

            if (passArr == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Passenger details are required.");
                return;
            }

            List<Passenger> passengers = new ArrayList<>();
            for (JsonElement el : passArr) {
                JsonObject pObj = el.getAsJsonObject();
                Passenger p = new Passenger();
                p.setPassengerName(getString(pObj, "passengerName"));
                p.setAge(pObj.has("age") && !pObj.get("age").isJsonNull() ? pObj.get("age").getAsInt() : 0);
                p.setGender(getString(pObj, "gender"));
                p.setBerthPreference(getString(pObj, "berthPreference"));
                passengers.add(p);
            }

            BookingDetails confirmed = bookingService.bookTickets(
                    userId, scheduleId, sourceStationId, destStationId, coachType, paymentMethod, passengers);
            JsonUtil.writeSuccess(resp, "Booking confirmed! PNR: " + confirmed.getPnr(), confirmed);
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, ex.getMessage());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Booking failed and rolled back: " + ex.getMessage());
        } catch (Exception ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid booking payload: " + ex.getMessage());
        }
    }

    private TrainSearchResult findScheduleTrain(int scheduleId, int sourceId, int destId) throws SQLException {
        model.Schedule s = trainDAO.getScheduleById(scheduleId);
        if (s == null) return null;
        List<TrainSearchResult> results = trainDAO.searchTrains(sourceId, destId, s.getJourneyDate());
        for (TrainSearchResult r : results) {
            if (r.getScheduleId() == scheduleId) {
                return r;
            }
        }
        return null;
    }

    private void handleCancel(HttpServletRequest req, HttpServletResponse resp, int userId) throws IOException {
        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            int bookingId = body.get("bookingId").getAsInt();
            String reason = getString(body, "reason");
            boolean isAdmin = SessionHelper.isAdmin(req);

            BookingDetails cancelled = bookingService.cancelBooking(bookingId, userId, isAdmin, reason);
            JsonUtil.writeSuccess(resp, "Booking cancelled successfully. Seats released.", cancelled);
        } catch (SecurityException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, ex.getMessage());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Cancellation failed: " + ex.getMessage());
        } catch (Exception ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid cancellation request.");
        }
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
