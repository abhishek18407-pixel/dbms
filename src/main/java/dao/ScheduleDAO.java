package dao;

import model.Schedule;
import util.DBConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC DAO for managing train schedules, journey dates, status, and seat availability.
 */
public class ScheduleDAO {

    public List<Schedule> getAllSchedulesWithSummary(Integer trainId, String searchQuery) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT s.schedule_id, s.train_id, s.journey_date, s.schedule_status, " +
                "t.train_number, t.train_name, t.train_type, " +
                "st_src.station_code AS source_code, st_dst.station_code AS dest_code, " +
                "r_first.departure_time, r_last.arrival_time, " +
                "(SELECT COALESCE(SUM(c.total_seats), 0) FROM coaches c WHERE c.train_id = t.train_id) AS total_seats, " +
                "(SELECT COUNT(*) FROM seat_reservations sr WHERE sr.schedule_id = s.schedule_id AND sr.reservation_status = 'BOOKED') AS booked_seats " +
                "FROM schedules s " +
                "INNER JOIN trains t ON s.train_id = t.train_id " +
                "LEFT JOIN train_routes r_first ON t.train_id = r_first.train_id " +
                "  AND r_first.stop_number = (SELECT MIN(r1.stop_number) FROM train_routes r1 WHERE r1.train_id = t.train_id) " +
                "LEFT JOIN stations st_src ON r_first.station_id = st_src.station_id " +
                "LEFT JOIN train_routes r_last ON t.train_id = r_last.train_id " +
                "  AND r_last.stop_number = (SELECT MAX(r2.stop_number) FROM train_routes r2 WHERE r2.train_id = t.train_id) " +
                "LEFT JOIN stations st_dst ON r_last.station_id = st_dst.station_id " +
                "WHERE 1=1 ");

        if (trainId != null) {
            sql.append(" AND s.train_id = ? ");
        }
        boolean hasSearch = searchQuery != null && !searchQuery.trim().isEmpty();
        if (hasSearch) {
            sql.append(" AND (t.train_number LIKE ? OR LOWER(t.train_name) LIKE LOWER(?) OR CAST(s.journey_date AS CHAR) LIKE ?) ");
        }
        sql.append(" ORDER BY s.journey_date ASC, t.train_number ASC");

        List<Schedule> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            if (trainId != null) {
                ps.setInt(idx++, trainId);
            }
            if (hasSearch) {
                String pattern = "%" + searchQuery.trim() + "%";
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
                ps.setString(idx, pattern);
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Schedule s = new Schedule();
                    s.setScheduleId(rs.getInt("schedule_id"));
                    s.setTrainId(rs.getInt("train_id"));
                    s.setJourneyDate(rs.getDate("journey_date").toString());
                    s.setScheduleStatus(rs.getString("schedule_status"));
                    s.setTrainNumber(rs.getString("train_number"));
                    s.setTrainName(rs.getString("train_name"));
                    s.setTrainType(rs.getString("train_type"));
                    s.setSourceCode(rs.getString("source_code"));
                    s.setDestinationCode(rs.getString("dest_code"));
                    Time dep = rs.getTime("departure_time");
                    Time arr = rs.getTime("arrival_time");
                    s.setDepartureTime(dep != null ? dep.toString().substring(0, 5) : "--:--");
                    s.setArrivalTime(arr != null ? arr.toString().substring(0, 5) : "--:--");
                    int total = rs.getInt("total_seats");
                    int booked = rs.getInt("booked_seats");
                    s.setTotalSeats(total);
                    s.setAvailableSeats(Math.max(0, total - booked));
                    list.add(s);
                }
            }
        }
        return list;
    }

    public Schedule getScheduleById(int scheduleId) throws SQLException {
        String sql = "SELECT s.schedule_id, s.train_id, s.journey_date, s.schedule_status, " +
                     "t.train_number, t.train_name, t.train_type " +
                     "FROM schedules s INNER JOIN trains t ON s.train_id = t.train_id " +
                     "WHERE s.schedule_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, scheduleId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Schedule s = new Schedule();
                s.setScheduleId(rs.getInt("schedule_id"));
                s.setTrainId(rs.getInt("train_id"));
                s.setJourneyDate(rs.getDate("journey_date").toString());
                s.setScheduleStatus(rs.getString("schedule_status"));
                s.setTrainNumber(rs.getString("train_number"));
                s.setTrainName(rs.getString("train_name"));
                s.setTrainType(rs.getString("train_type"));
                return s;
            }
        }
    }

    public Schedule addSchedule(Schedule schedule) throws SQLException {
        String sql = "INSERT INTO schedules (train_id, journey_date, schedule_status) VALUES (?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, schedule.getTrainId());
            ps.setDate(2, Date.valueOf(schedule.getJourneyDate()));
            ps.setString(3, schedule.getScheduleStatus() != null ? schedule.getScheduleStatus() : "ON_TIME");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    schedule.setScheduleId(keys.getInt(1));
                }
            }
            return schedule;
        }
    }

    public boolean updateSchedule(int scheduleId, String journeyDate, String status) throws SQLException {
        String sql = "UPDATE schedules SET journey_date = ?, schedule_status = ? WHERE schedule_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(journeyDate));
            ps.setString(2, status);
            ps.setInt(3, scheduleId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateScheduleStatus(int scheduleId, String status) throws SQLException {
        String sql = "UPDATE schedules SET schedule_status = ? WHERE schedule_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, scheduleId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteSchedule(int scheduleId) throws SQLException {
        String sql = "DELETE FROM schedules WHERE schedule_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, scheduleId);
            return ps.executeUpdate() > 0;
        }
    }
}
