package controller;

import com.google.gson.JsonObject;
import dao.AdminDAO;
import dao.BookingDAO;
import dao.ScheduleDAO;
import dao.StationDAO;
import dao.TrainDAO;
import dao.UserDAO;
import model.BookingDetails;
import model.Schedule;
import model.Station;
import model.Train;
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
 * Central Administrator Servlet handling dashboard stats, reports, payments,
 * cancellations, booking queries, and POST-based management operations.
 */
public class AdminServlet extends HttpServlet {

    private final AdminDAO adminDAO = new AdminDAO();
    private final BookingDAO bookingDAO = new BookingDAO();
    private final UserDAO userDAO = new UserDAO();
    private final TrainDAO trainDAO = new TrainDAO();
    private final StationDAO stationDAO = new StationDAO();
    private final ScheduleDAO scheduleDAO = new ScheduleDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;

        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            switch (path) {
                case "/stats":
                    JsonUtil.writeSuccess(resp, "Dashboard stats retrieved", adminDAO.getDashboardStats());
                    break;
                case "/bookings": {
                    String status = req.getParameter("status");
                    String q = req.getParameter("q");
                    int page = parseIntOrDefault(req.getParameter("page"), 1);
                    int pageSize = parseIntOrDefault(req.getParameter("pageSize"), 10);
                    List<BookingDetails> bookings = bookingDAO.getAllBookings(status, q, page, pageSize);
                    int total = bookingDAO.countBookings(status, q);

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("items", bookings);
                    payload.put("total", total);
                    payload.put("page", page);
                    payload.put("pageSize", pageSize);
                    JsonUtil.writeSuccess(resp, "Bookings retrieved", payload);
                    break;
                }
                case "/trains": {
                    String q = req.getParameter("q");
                    JsonUtil.writeSuccess(resp, "Trains retrieved", trainDAO.getAllTrainsWithSummary(false, q));
                    break;
                }
                case "/stations": {
                    String q = req.getParameter("q");
                    JsonUtil.writeSuccess(resp, "Stations retrieved", stationDAO.searchStations(q));
                    break;
                }
                case "/schedules": {
                    String tid = req.getParameter("trainId");
                    String q = req.getParameter("q");
                    Integer trainId = (tid != null && !tid.isBlank()) ? Integer.parseInt(tid) : null;
                    JsonUtil.writeSuccess(resp, "Schedules retrieved", scheduleDAO.getAllSchedulesWithSummary(trainId, q));
                    break;
                }
                case "/users":
                    JsonUtil.writeSuccess(resp, "Users retrieved", userDAO.getAllUsers());
                    break;
                case "/payments":
                    JsonUtil.writeSuccess(resp, "Payments retrieved", adminDAO.getAllPayments());
                    break;
                case "/cancellations":
                    JsonUtil.writeSuccess(resp, "Cancellations retrieved", adminDAO.getAllCancellations());
                    break;
                case "/reports":
                    JsonUtil.writeSuccess(resp, "Revenue report retrieved", adminDAO.getTrainRevenueReport());
                    break;
                default:
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            }
        } catch (NumberFormatException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid numeric parameter.");
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Admin query error: " + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;

        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            switch (path) {
                case "/trains/add": {
                    String num = getString(body, "trainNumber");
                    String name = getString(body, "trainName");
                    String type = getString(body, "trainType");
                    boolean active = !body.has("active") || body.get("active").getAsBoolean();
                    if (!ValidationUtil.isValidTrainNumber(num) || ValidationUtil.isBlank(name) || !ValidationUtil.isValidTrainType(type)) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid train number, name, and type are required.");
                        return;
                    }
                    Train t = new Train(0, num, name, type, active);
                    if (body.has("sourceStationId") && body.has("destinationStationId")) {
                        int srcId = body.get("sourceStationId").getAsInt();
                        int dstId = body.get("destinationStationId").getAsInt();
                        String dep = getString(body, "departureTime");
                        String arr = getString(body, "arrivalTime");
                        String coachNo = body.has("coachNumber") ? getString(body, "coachNumber") : "S1";
                        String coachType = body.has("coachType") ? getString(body, "coachType") : "SL";
                        int totalSeats = body.has("totalSeats") ? body.get("totalSeats").getAsInt() : 12;
                        if (ValidationUtil.isBlank(dep) || ValidationUtil.isBlank(arr)
                                || ValidationUtil.isBlank(coachNo)
                                || !ValidationUtil.isValidCoachType(coachType)
                                || totalSeats < 1 || totalSeats > 120) {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST,
                                    "Valid departure/arrival times, coach number, coach type, and seat count (1-120) required.");
                            return;
                        }
                        Train created = trainDAO.addCompleteTrainTransaction(t, srcId, dstId, dep, arr, coachNo, coachType, totalSeats);
                        JsonUtil.writeSuccess(resp, "Train, route, and seats created successfully.", created);
                    } else {
                        JsonUtil.writeSuccess(resp, "Train added.", trainDAO.addTrain(t));
                    }
                    break;
                }
                case "/trains/update": {
                    int trainId = body.get("trainId").getAsInt();
                    String num = getString(body, "trainNumber");
                    String name = getString(body, "trainName");
                    String type = getString(body, "trainType");
                    boolean active = body.has("active") && body.get("active").getAsBoolean();
                    if (trainId <= 0 || !ValidationUtil.isValidTrainNumber(num) || ValidationUtil.isBlank(name) || !ValidationUtil.isValidTrainType(type)) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid train details are required.");
                        return;
                    }
                    Train train = new Train(trainId, num, name, type, active);
                    if (trainDAO.updateTrain(train)) {
                        JsonUtil.writeSuccess(resp, "Train updated successfully.", train);
                    } else {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Train not found.");
                    }
                    break;
                }
                case "/trains/delete": {
                    int trainId = body.get("trainId").getAsInt();
                    try {
                        if (trainDAO.deleteTrain(trainId)) {
                            JsonUtil.writeSuccess(resp, "Train deleted.", null);
                        } else {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Train not found.");
                        }
                    } catch (SQLException fkEx) {
                        if (fkEx.getErrorCode() == 1451) {
                            trainDAO.setTrainActive(trainId, false);
                            JsonUtil.writeSuccess(resp, "Train has existing bookings; deactivated instead.", null);
                        } else {
                            throw fkEx;
                        }
                    }
                    break;
                }
                case "/stations/add": {
                    String code = getString(body, "stationCode");
                    String name = getString(body, "stationName");
                    String city = getString(body, "city");
                    String state = getString(body, "state");
                    if (!ValidationUtil.isValidStationCode(code) || ValidationUtil.isBlank(name) || ValidationUtil.isBlank(city) || ValidationUtil.isBlank(state)) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Station code, name, city, and state are required.");
                        return;
                    }
                    Station created = stationDAO.addStation(new Station(0, code, name, city, state));
                    JsonUtil.writeSuccess(resp, "Station added successfully.", created);
                    break;
                }
                case "/stations/update": {
                    int stationId = body.get("stationId").getAsInt();
                    String code = getString(body, "stationCode");
                    String name = getString(body, "stationName");
                    String city = getString(body, "city");
                    String state = getString(body, "state");
                    if (stationId <= 0 || !ValidationUtil.isValidStationCode(code) || ValidationUtil.isBlank(name) || ValidationUtil.isBlank(city) || ValidationUtil.isBlank(state)) {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid station ID, code, name, city, and state are required.");
                        return;
                    }
                    Station st = new Station(stationId, code, name, city, state);
                    if (stationDAO.updateStation(st)) {
                        JsonUtil.writeSuccess(resp, "Station updated successfully.", st);
                    } else {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Station not found.");
                    }
                    break;
                }
                case "/stations/delete": {
                    int stationId = body.get("stationId").getAsInt();
                    try {
                        if (stationDAO.deleteStation(stationId)) {
                            JsonUtil.writeSuccess(resp, "Station deleted.", null);
                        } else {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Station not found.");
                        }
                    } catch (SQLException fkEx) {
                        if (fkEx.getErrorCode() == 1451) {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Cannot delete station: referenced by train routes or bookings.");
                        } else {
                            throw fkEx;
                        }
                    }
                    break;
                }
                case "/schedules/add": {
                    Schedule s = new Schedule();
                    s.setTrainId(body.get("trainId").getAsInt());
                    s.setJourneyDate(getString(body, "journeyDate"));
                    s.setScheduleStatus(body.has("scheduleStatus") ? getString(body, "scheduleStatus") : "ON_TIME");
                    Schedule created = scheduleDAO.addSchedule(s);
                    JsonUtil.writeSuccess(resp, "Schedule added successfully.", created);
                    break;
                }
                case "/schedules/update": {
                    int scheduleId = body.get("scheduleId").getAsInt();
                    String journeyDate = getString(body, "journeyDate");
                    String status = getString(body, "scheduleStatus");
                    boolean ok = !ValidationUtil.isBlank(journeyDate)
                            ? scheduleDAO.updateSchedule(scheduleId, journeyDate, status)
                            : scheduleDAO.updateScheduleStatus(scheduleId, status);
                    if (ok) {
                        JsonUtil.writeSuccess(resp, "Schedule updated successfully.", null);
                    } else {
                        JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Schedule not found.");
                    }
                    break;
                }
                case "/schedules/delete": {
                    int scheduleId = body.get("scheduleId").getAsInt();
                    try {
                        if (scheduleDAO.deleteSchedule(scheduleId)) {
                            JsonUtil.writeSuccess(resp, "Schedule deleted.", null);
                        } else {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Schedule not found.");
                        }
                    } catch (SQLException fkEx) {
                        if (fkEx.getErrorCode() == 1451) {
                            JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT,
                                    "Cannot delete schedule with existing bookings. Mark it CANCELLED instead.");
                        } else {
                            throw fkEx;
                        }
                    }
                    break;
                }
                default:
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            }
        } catch (IllegalArgumentException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Duplicate record already exists.");
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Admin database error: " + ex.getMessage());
            }
        } catch (Exception ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid request payload: " + ex.getMessage());
        }
    }

    private int parseIntOrDefault(String val, int fallback) {
        try {
            return (val != null && !val.isBlank()) ? Math.max(1, Integer.parseInt(val)) : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
