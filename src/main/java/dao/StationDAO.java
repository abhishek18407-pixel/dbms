package dao;

import model.Station;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class StationDAO {

    public List<Station> getAllStations() throws SQLException {
        return searchStations(null);
    }

    public List<Station> searchStations(String query) throws SQLException {
        boolean hasQ = query != null && !query.trim().isEmpty();
        String sql = hasQ
                ? "SELECT station_id, station_code, station_name, city, state FROM stations " +
                  "WHERE UPPER(station_code) LIKE UPPER(?) OR LOWER(station_name) LIKE LOWER(?) " +
                  "OR LOWER(city) LIKE LOWER(?) OR LOWER(state) LIKE LOWER(?) ORDER BY station_name ASC"
                : "SELECT station_id, station_code, station_name, city, state FROM stations ORDER BY station_name ASC";
        List<Station> stations = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (hasQ) {
                String pattern = "%" + query.trim() + "%";
                ps.setString(1, pattern);
                ps.setString(2, pattern);
                ps.setString(3, pattern);
                ps.setString(4, pattern);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    stations.add(mapRow(rs));
                }
            }
        }
        return stations;
    }

    public Station getStationById(int stationId) throws SQLException {
        String sql = "SELECT station_id, station_code, station_name, city, state FROM stations WHERE station_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, stationId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Station findByCodeOrName(String query) throws SQLException {
        if (query == null || query.trim().isEmpty()) return null;
        String trimmed = query.trim();
        String sql = "SELECT station_id, station_code, station_name, city, state FROM stations " +
                     "WHERE UPPER(station_code) = UPPER(?) OR LOWER(station_name) = LOWER(?) OR LOWER(city) = LOWER(?) " +
                     "ORDER BY station_id ASC LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, trimmed);
            ps.setString(2, trimmed);
            ps.setString(3, trimmed);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Station addStation(Station station) throws SQLException {
        String sql = "INSERT INTO stations (station_code, station_name, city, state) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, station.getStationCode().trim().toUpperCase());
            ps.setString(2, station.getStationName().trim());
            ps.setString(3, station.getCity().trim());
            ps.setString(4, station.getState() != null ? station.getState().trim() : "");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    station.setStationId(keys.getInt(1));
                }
            }
            return station;
        }
    }

    public boolean updateStation(Station station) throws SQLException {
        String sql = "UPDATE stations SET station_code = ?, station_name = ?, city = ?, state = ? WHERE station_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, station.getStationCode().trim().toUpperCase());
            ps.setString(2, station.getStationName().trim());
            ps.setString(3, station.getCity().trim());
            ps.setString(4, station.getState() != null ? station.getState().trim() : "");
            ps.setInt(5, station.getStationId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteStation(int stationId) throws SQLException {
        String sql = "DELETE FROM stations WHERE station_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, stationId);
            return ps.executeUpdate() > 0;
        }
    }

    private Station mapRow(ResultSet rs) throws SQLException {
        return new Station(
                rs.getInt("station_id"),
                rs.getString("station_code"),
                rs.getString("station_name"),
                rs.getString("city"),
                rs.getString("state")
        );
    }
}
