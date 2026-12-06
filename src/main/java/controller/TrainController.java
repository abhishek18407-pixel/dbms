package controller;

import com.google.gson.JsonObject;
import dao.TrainDAO;
import model.Coach;
import model.Schedule;
import model.Train;
import model.TrainAvailability;
import model.TrainRoute;
import model.TrainSearchResult;
import service.TrainService;
import util.JsonUtil;
import util.ValidationUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Servlet controller handling train search, live class availability, and admin train management.
 */
public class TrainController extends HttpServlet {

    private final TrainDAO trainDAO = new TrainDAO();
    private final TrainService trainService = new TrainService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            switch (path) {
                case "":
                case "/": {
                    boolean activeOnly = "true".equalsIgnoreCase(req.getParameter("activeOnly"));
                    List<Train> trains = trainDAO.getAllTrains(activeOnly);
                    JsonUtil.writeSuccess(resp, "Trains retrieved", trains);
                    break;
                }
                case "/search": {
                    handleSearch(req, resp);
                    break;
                }
                case "/availability": {
                    handleAvailabilityCheck(req, resp);
                    break;
                }
                case "/details": {
                    int trainId = Integer.parseInt(req.getParameter("trainId"));
                    Train train = trainDAO.getTrainById(trainId);
                    if (train == null) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Train not found.");
                        return;
                    }
                    Map<String, Object> payload = new HashMap<>();
                    payload.put("train", train);
                    payload.put("routes", trainDAO.getRoutesByTrainId(trainId));
                    payload.put("coaches", trainDAO.getCoachesByTrainId(trainId));
                    payload.put("schedules", trainDAO.getAllSchedules(trainId));
                    JsonUtil.writeSuccess(resp, "Train details retrieved", payload);
                    break;
                }
                case "/schedules": {
                    String tidParam = req.getParameter("trainId");
                    Integer tid = !ValidationUtil.isBlank(tidParam) ? Integer.parseInt(tidParam) : null;
                    JsonUtil.writeSuccess(resp, "Schedules retrieved", trainDAO.getAllSchedules(tid));
                    break;
                }
                default:
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            }
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            switch (path) {
                case "":
                case "/": {
                    String num = getString(body, "trainNumber");
                    String name = getString(body, "trainName");
                    String type = getString(body, "trainType");
                    boolean active = !body.has("active") || body.get("active").getAsBoolean();

                    if (!ValidationUtil.isValidTrainNumber(num) || ValidationUtil.isBlank(name) || !ValidationUtil.isValidTrainType(type)) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid 4-6 digit train number, name, and train type are required.");
                        return;
                    }
                    Train created = trainDAO.addTrain(new Train(0, num, name, type, active));
                    JsonUtil.writeSuccess(resp, "Train created successfully.", created);
                    break;
                }
                case "/routes": {
                    TrainRoute r = new TrainRoute();
                    r.setTrainId(body.get("trainId").getAsInt());
                    r.setStationId(body.get("stationId").getAsInt());
                    r.setStopNumber(body.get("stopNumber").getAsInt());
                    r.setArrivalTime(getString(body, "arrivalTime"));
                    r.setDepartureTime(getString(body, "departureTime"));
                    r.setDayNumber(body.has("dayNumber") ? body.get("dayNumber").getAsInt() : 1);
                    if (r.getStopNumber() < 1 || r.getDayNumber() < 1) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Stop number and day number must be >= 1.");
                        return;
                    }
                    TrainRoute created = trainDAO.addRouteStop(r);
                    JsonUtil.writeSuccess(resp, "Route stop added.", created);
                    break;
                }
                case "/schedules": {
                    Schedule s = new Schedule();
                    s.setTrainId(body.get("trainId").getAsInt());
                    s.setJourneyDate(getString(body, "journeyDate"));
                    s.setScheduleStatus(body.has("scheduleStatus") ? getString(body, "scheduleStatus") : "ON_TIME");
                    Schedule created = trainDAO.addSchedule(s);
                    JsonUtil.writeSuccess(resp, "Schedule added.", created);
                    break;
                }
                case "/coaches": {
                    Coach c = new Coach();
                    c.setTrainId(body.get("trainId").getAsInt());
                    c.setCoachNumber(getString(body, "coachNumber"));
                    c.setCoachType(getString(body, "coachType"));
                    c.setTotalSeats(body.get("totalSeats").getAsInt());
                    if (ValidationUtil.isBlank(c.getCoachNumber()) || !ValidationUtil.isValidCoachType(c.getCoachType()) || c.getTotalSeats() < 1 || c.getTotalSeats() > 100) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid coach number, type (1A/2A/3A/SL/CC/EC), and seat count (1-100) required.");
                        return;
                    }
                    Coach created = trainDAO.addCoachWithSeats(c);
                    JsonUtil.writeSuccess(resp, "Coach and " + created.getTotalSeats() + " seats created.", created);
                    break;
                }
                default:
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            }
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Duplicate entry (train number, stop, coach, or schedule already exists).");
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Database error: " + ex.getMessage());
            }
        } catch (Exception ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid request payload: " + ex.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            if ("/schedules".equals(path)) {
                int scheduleId = body.get("scheduleId").getAsInt();
                String status = getString(body, "scheduleStatus");
                if (trainDAO.updateScheduleStatus(scheduleId, status)) {
                    JsonUtil.writeSuccess(resp, "Schedule status updated.", null);
                } else {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Schedule not found.");
                }
                return;
            }

            int trainId = body.get("trainId").getAsInt();
            String num = getString(body, "trainNumber");
            String name = getString(body, "trainName");
            String type = getString(body, "trainType");
            boolean active = body.has("active") && body.get("active").getAsBoolean();

            if (!ValidationUtil.isValidTrainNumber(num) || ValidationUtil.isBlank(name) || !ValidationUtil.isValidTrainType(type)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid train details are required.");
                return;
            }
            Train train = new Train(trainId, num, name, type, active);
            if (trainDAO.updateTrain(train)) {
                JsonUtil.writeSuccess(resp, "Train updated successfully.", train);
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Train not found.");
            }
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Error updating train: " + ex.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();

        try {
            int id = Integer.parseInt(req.getParameter("id"));
            switch (path) {
                case "/routes":
                    if (trainDAO.deleteRouteStop(id)) {
                        JsonUtil.writeSuccess(resp, "Route stop removed.", null);
                    } else {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Route stop not found.");
                    }
                    break;
                case "/coaches":
                    if (trainDAO.deleteCoach(id)) {
                        JsonUtil.writeSuccess(resp, "Coach deleted.", null);
                    } else {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Coach not found.");
                    }
                    break;
                default:
                    try {
                        if (trainDAO.deleteTrain(id)) {
                            JsonUtil.writeSuccess(resp, "Train deleted permanently.", null);
                        } else {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Train not found.");
                        }
                    } catch (SQLException fkEx) {
                        if (fkEx.getErrorCode() == 1451) {
                            trainDAO.setTrainActive(id, false);
                            JsonUtil.writeSuccess(resp, "Train has existing bookings; deactivated instead of deleting.", null);
                        } else {
                            throw fkEx;
                        }
                    }
            }
        } catch (NumberFormatException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid numeric id is required.");
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Delete error: " + ex.getMessage());
        }
    }

    private void handleSearch(HttpServletRequest req, HttpServletResponse resp) throws IOException, SQLException {
        String source = req.getParameter("sourceId");
        if (ValidationUtil.isBlank(source)) source = req.getParameter("source");
        String dest = req.getParameter("destId");
        if (ValidationUtil.isBlank(dest)) dest = req.getParameter("destination");
        String dateParam = req.getParameter("date");

        List<TrainSearchResult> results = trainService.searchTrains(source, dest, dateParam);
        JsonUtil.writeSuccess(resp, "Search completed", results);
    }

    private void handleAvailabilityCheck(HttpServletRequest req, HttpServletResponse resp) throws IOException, SQLException {
        int scheduleId = Integer.parseInt(req.getParameter("scheduleId"));
        int sourceId = Integer.parseInt(req.getParameter("sourceId"));
        int destId = Integer.parseInt(req.getParameter("destId"));
        String coachType = req.getParameter("coachType");

        TrainAvailability availability = trainService.checkClassAvailability(scheduleId, coachType, sourceId, destId);
        JsonUtil.writeSuccess(resp, "Availability retrieved", availability);
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
