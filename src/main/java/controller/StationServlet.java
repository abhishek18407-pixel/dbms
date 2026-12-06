package controller;

import com.google.gson.JsonObject;
import dao.StationDAO;
import model.Station;
import util.JsonUtil;
import util.ValidationUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

public class StationServlet extends HttpServlet {

    private final StationDAO stationDAO = new StationDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            List<Station> stations = stationDAO.getAllStations();
            JsonUtil.writeSuccess(resp, "Stations retrieved", stations);
        } catch (SQLException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Error loading stations: " + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            String code = getString(body, "stationCode");
            String name = getString(body, "stationName");
            String city = getString(body, "city");
            String state = getString(body, "state");

            if (!ValidationUtil.isValidStationCode(code) || ValidationUtil.isBlank(name) || ValidationUtil.isBlank(city)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid station code (2-10 alphanumeric chars), name, and city are required.");
                return;
            }

            Station station = new Station(0, code.trim().toUpperCase(), name.trim(), city.trim(), state != null ? state.trim() : "");
            Station created = stationDAO.addStation(station);
            JsonUtil.writeSuccess(resp, "Station added successfully.", created);
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Station code already exists.");
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Error adding station: " + ex.getMessage());
            }
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;

        try {
            JsonObject body = JsonUtil.readJsonBody(req);
            int stationId = body.has("stationId") ? body.get("stationId").getAsInt() : 0;
            String code = getString(body, "stationCode");
            String name = getString(body, "stationName");
            String city = getString(body, "city");
            String state = getString(body, "state");

            if (stationId <= 0 || !ValidationUtil.isValidStationCode(code) || ValidationUtil.isBlank(name) || ValidationUtil.isBlank(city)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid station ID, code, name, and city are required.");
                return;
            }

            Station station = new Station(stationId, code.trim().toUpperCase(), name.trim(), city.trim(), state != null ? state.trim() : "");
            if (stationDAO.updateStation(station)) {
                JsonUtil.writeSuccess(resp, "Station updated successfully.", station);
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Station not found.");
            }
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Station code already exists.");
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Error updating station: " + ex.getMessage());
            }
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!SessionHelper.requireAdmin(req, resp)) return;

        String idParam = req.getParameter("id");
        if (ValidationUtil.isBlank(idParam)) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Station id is required.");
            return;
        }
        try {
            int stationId = Integer.parseInt(idParam);
            if (stationDAO.deleteStation(stationId)) {
                JsonUtil.writeSuccess(resp, "Station deleted successfully.", null);
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Station not found.");
            }
        } catch (NumberFormatException ex) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid station id.");
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1451) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Cannot delete station: it is referenced by existing train routes or bookings.");
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Error deleting station: " + ex.getMessage());
            }
        }
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && !obj.get(key).isJsonNull()) ? obj.get(key).getAsString() : null;
    }
}
