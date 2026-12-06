package dao;

import model.Coach;
import model.Schedule;
import model.Train;
import model.TrainAvailability;
import model.TrainRoute;
import model.TrainSearchResult;
import util.DBConnection;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class TrainDAO {

    public List<Train> getAllTrains(boolean activeOnly) throws SQLException {
        return getAllTrainsWithSummary(activeOnly, null);
    }

    public List<Train> getAllTrainsWithSummary(boolean activeOnly, String searchQuery) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT t.train_id, t.train_number, t.train_name, t.train_type, t.active, " +
                "st_src.station_id AS src_id, st_src.station_code AS src_code, st_src.station_name AS src_name, " +
                "st_dst.station_id AS dst_id, st_dst.station_code AS dst_code, st_dst.station_name AS dst_name, " +
                "r_first.departure_time, r_last.arrival_time, " +
                "(SELECT COALESCE(SUM(c.total_seats), 0) FROM coaches c WHERE c.train_id = t.train_id) AS total_seats " +
                "FROM trains t " +
                "LEFT JOIN train_routes r_first ON t.train_id = r_first.train_id " +
                "  AND r_first.stop_number = (SELECT MIN(r1.stop_number) FROM train_routes r1 WHERE r1.train_id = t.train_id) " +
                "LEFT JOIN stations st_src ON r_first.station_id = st_src.station_id " +
                "LEFT JOIN train_routes r_last ON t.train_id = r_last.train_id " +
                "  AND r_last.stop_number = (SELECT MAX(r2.stop_number) FROM train_routes r2 WHERE r2.train_id = t.train_id) " +
                "LEFT JOIN stations st_dst ON r_last.station_id = st_dst.station_id " +
                "WHERE 1=1 ");
        if (activeOnly) {
            sql.append(" AND t.active = 1 ");
        }
        boolean hasQ = searchQuery != null && !searchQuery.trim().isEmpty();
        if (hasQ) {
            sql.append(" AND (t.train_number LIKE ? OR LOWER(t.train_name) LIKE LOWER(?)) ");
        }
        sql.append(" ORDER BY t.train_number ASC");

        List<Train> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (hasQ) {
                String pattern = "%" + searchQuery.trim() + "%";
                ps.setString(1, pattern);
                ps.setString(2, pattern);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Train t = mapTrain(rs);
                    int srcId = rs.getInt("src_id");
                    if (!rs.wasNull()) t.setSourceStationId(srcId);
                    t.setSourceCode(rs.getString("src_code"));
                    t.setSourceStation(rs.getString("src_name"));
                    int dstId = rs.getInt("dst_id");
                    if (!rs.wasNull()) t.setDestinationStationId(dstId);
                    t.setDestinationCode(rs.getString("dst_code"));
                    t.setDestinationStation(rs.getString("dst_name"));
                    Time dep = rs.getTime("departure_time");
                    Time arr = rs.getTime("arrival_time");
                    t.setDepartureTime(dep != null ? dep.toString().substring(0, 5) : "--:--");
                    t.setArrivalTime(arr != null ? arr.toString().substring(0, 5) : "--:--");
                    t.setTotalSeats(rs.getInt("total_seats"));
                    list.add(t);
                }
            }
        }
        return list;
    }

    /**
     * Atomically creates a train along with its initial source/destination route stops
     * and initial coach with physical seats inside one JDBC transaction.
     */
    public Train addCompleteTrainTransaction(
            Train train,
            int sourceStationId,
            int destinationStationId,
            String departureTime,
            String arrivalTime,
            String coachNumber,
            String coachType,
            int totalSeats) throws SQLException {
        if (sourceStationId == destinationStationId) {
            throw new IllegalArgumentException("Source and destination stations cannot be the same.");
        }
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            String insertTrain = "INSERT INTO trains (train_number, train_name, train_type, active) VALUES (?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertTrain, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, train.getTrainNumber().trim());
                ps.setString(2, train.getTrainName().trim());
                ps.setString(3, train.getTrainType().trim());
                ps.setInt(4, train.isActive() ? 1 : 0);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) train.setTrainId(keys.getInt(1));
                }
            }

            String insertRoute = "INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertRoute)) {
                ps.setInt(1, train.getTrainId());
                ps.setInt(2, sourceStationId);
                ps.setInt(3, 1);
                ps.setNull(4, Types.TIME);
                ps.setTime(5, Time.valueOf(normalizeTime(departureTime)));
                ps.setInt(6, 1);
                ps.executeUpdate();

                ps.setInt(1, train.getTrainId());
                ps.setInt(2, destinationStationId);
                ps.setInt(3, 2);
                ps.setTime(4, Time.valueOf(normalizeTime(arrivalTime)));
                ps.setNull(5, Types.TIME);
                ps.setInt(6, 1);
                ps.executeUpdate();
            }

            String insertCoach = "INSERT INTO coaches (train_id, coach_number, coach_type, total_seats) VALUES (?, ?, ?, ?)";
            int coachId = 0;
            try (PreparedStatement ps = conn.prepareStatement(insertCoach, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, train.getTrainId());
                ps.setString(2, coachNumber.trim().toUpperCase());
                ps.setString(3, coachType.trim().toUpperCase());
                ps.setInt(4, totalSeats);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) coachId = keys.getInt(1);
                }
            }

            String insertSeat = "INSERT INTO seats (coach_id, seat_number, seat_type) VALUES (?, ?, ?)";
            try (PreparedStatement psSeat = conn.prepareStatement(insertSeat)) {
                for (int i = 1; i <= totalSeats; i++) {
                    psSeat.setInt(1, coachId);
                    psSeat.setInt(2, i);
                    psSeat.setString(3, resolveSeatType(coachType, i));
                    psSeat.addBatch();
                }
                psSeat.executeBatch();
            }

            conn.commit();
            return train;
        } catch (SQLException | RuntimeException ex) {
            DBConnection.rollbackQuietly(conn);
            throw ex;
        } finally {
            DBConnection.resetAutoCommitQuietly(conn);
            if (conn != null) conn.close();
        }
    }

    public Train getTrainById(int trainId) throws SQLException {
        String sql = "SELECT train_id, train_number, train_name, train_type, active FROM trains WHERE train_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, trainId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapTrain(rs) : null;
            }
        }
    }

    public Train addTrain(Train train) throws SQLException {
        String sql = "INSERT INTO trains (train_number, train_name, train_type, active) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, train.getTrainNumber().trim());
            ps.setString(2, train.getTrainName().trim());
            ps.setString(3, train.getTrainType().trim());
            ps.setInt(4, train.isActive() ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    train.setTrainId(keys.getInt(1));
                }
            }
            return train;
        }
    }

    public boolean updateTrain(Train train) throws SQLException {
        String sql = "UPDATE trains SET train_number = ?, train_name = ?, train_type = ?, active = ? WHERE train_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, train.getTrainNumber().trim());
            ps.setString(2, train.getTrainName().trim());
            ps.setString(3, train.getTrainType().trim());
            ps.setInt(4, train.isActive() ? 1 : 0);
            ps.setInt(5, train.getTrainId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean setTrainActive(int trainId, boolean active) throws SQLException {
        String sql = "UPDATE trains SET active = ? WHERE train_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, active ? 1 : 0);
            ps.setInt(2, trainId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteTrain(int trainId) throws SQLException {
        String sql = "DELETE FROM trains WHERE train_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, trainId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---- Routes ----

    public List<TrainRoute> getRoutesByTrainId(int trainId) throws SQLException {
        String sql = "SELECT tr.route_id, tr.train_id, tr.station_id, tr.stop_number, tr.arrival_time, " +
                     "tr.departure_time, tr.day_number, s.station_code, s.station_name, s.city " +
                     "FROM train_routes tr " +
                     "INNER JOIN stations s ON tr.station_id = s.station_id " +
                     "WHERE tr.train_id = ? ORDER BY tr.stop_number ASC";
        List<TrainRoute> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, trainId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TrainRoute r = new TrainRoute();
                    r.setRouteId(rs.getInt("route_id"));
                    r.setTrainId(rs.getInt("train_id"));
                    r.setStationId(rs.getInt("station_id"));
                    r.setStopNumber(rs.getInt("stop_number"));
                    Time arr = rs.getTime("arrival_time");
                    Time dep = rs.getTime("departure_time");
                    r.setArrivalTime(arr != null ? arr.toString().substring(0, 5) : null);
                    r.setDepartureTime(dep != null ? dep.toString().substring(0, 5) : null);
                    r.setDayNumber(rs.getInt("day_number"));
                    r.setStationCode(rs.getString("station_code"));
                    r.setStationName(rs.getString("station_name"));
                    r.setCity(rs.getString("city"));
                    list.add(r);
                }
            }
        }
        return list;
    }

    public TrainRoute addRouteStop(TrainRoute route) throws SQLException {
        String sql = "INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) " +
                     "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, route.getTrainId());
            ps.setInt(2, route.getStationId());
            ps.setInt(3, route.getStopNumber());
            if (route.getArrivalTime() != null && !route.getArrivalTime().isBlank()) {
                ps.setTime(4, Time.valueOf(normalizeTime(route.getArrivalTime())));
            } else {
                ps.setNull(4, Types.TIME);
            }
            if (route.getDepartureTime() != null && !route.getDepartureTime().isBlank()) {
                ps.setTime(5, Time.valueOf(normalizeTime(route.getDepartureTime())));
            } else {
                ps.setNull(5, Types.TIME);
            }
            ps.setInt(6, route.getDayNumber());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    route.setRouteId(keys.getInt(1));
                }
            }
            return route;
        }
    }

    public boolean deleteRouteStop(int routeId) throws SQLException {
        String sql = "DELETE FROM train_routes WHERE route_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, routeId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---- Schedules ----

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

    public List<Schedule> getAllSchedules(Integer trainId) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT s.schedule_id, s.train_id, s.journey_date, s.schedule_status, " +
                "t.train_number, t.train_name, t.train_type " +
                "FROM schedules s INNER JOIN trains t ON s.train_id = t.train_id ");
        if (trainId != null) {
            sql.append("WHERE s.train_id = ? ");
        }
        sql.append("ORDER BY s.journey_date ASC, t.train_number ASC");

        List<Schedule> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (trainId != null) {
                ps.setInt(1, trainId);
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
                    list.add(s);
                }
            }
        }
        return list;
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

    public boolean updateScheduleStatus(int scheduleId, String status) throws SQLException {
        String sql = "UPDATE schedules SET schedule_status = ? WHERE schedule_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, scheduleId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---- Coaches & Auto Seat Generation ----

    public List<Coach> getCoachesByTrainId(int trainId) throws SQLException {
        String sql = "SELECT coach_id, train_id, coach_number, coach_type, total_seats FROM coaches WHERE train_id = ? ORDER BY coach_type, coach_number";
        List<Coach> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, trainId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Coach c = new Coach();
                    c.setCoachId(rs.getInt("coach_id"));
                    c.setTrainId(rs.getInt("train_id"));
                    c.setCoachNumber(rs.getString("coach_number"));
                    c.setCoachType(rs.getString("coach_type"));
                    c.setTotalSeats(rs.getInt("total_seats"));
                    list.add(c);
                }
            }
        }
        return list;
    }

    /**
     * Inserts a coach and generates all physical seats inside one JDBC transaction.
     */
    public Coach addCoachWithSeats(Coach coach) throws SQLException {
        String insertCoachSql = "INSERT INTO coaches (train_id, coach_number, coach_type, total_seats) VALUES (?, ?, ?, ?)";
        String insertSeatSql = "INSERT INTO seats (coach_id, seat_number, seat_type) VALUES (?, ?, ?)";
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement psCoach = conn.prepareStatement(insertCoachSql, Statement.RETURN_GENERATED_KEYS)) {
                psCoach.setInt(1, coach.getTrainId());
                psCoach.setString(2, coach.getCoachNumber().trim().toUpperCase());
                psCoach.setString(3, coach.getCoachType().trim().toUpperCase());
                psCoach.setInt(4, coach.getTotalSeats());
                psCoach.executeUpdate();

                try (ResultSet keys = psCoach.getGeneratedKeys()) {
                    if (keys.next()) {
                        coach.setCoachId(keys.getInt(1));
                    }
                }
            }

            try (PreparedStatement psSeat = conn.prepareStatement(insertSeatSql)) {
                for (int i = 1; i <= coach.getTotalSeats(); i++) {
                    psSeat.setInt(1, coach.getCoachId());
                    psSeat.setInt(2, i);
                    psSeat.setString(3, resolveSeatType(coach.getCoachType(), i));
                    psSeat.addBatch();
                }
                psSeat.executeBatch();
            }

            conn.commit();
            return coach;
        } catch (SQLException ex) {
            DBConnection.rollbackQuietly(conn);
            throw ex;
        } finally {
            DBConnection.resetAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public boolean deleteCoach(int coachId) throws SQLException {
        String sql = "DELETE FROM coaches WHERE coach_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, coachId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---- Train Search ----

    public List<TrainSearchResult> searchTrains(int sourceStationId, int destStationId, String journeyDate) throws SQLException {
        String sql = "SELECT sc.schedule_id, t.train_id, t.train_number, t.train_name, t.train_type, " +
                     "sc.journey_date, sc.schedule_status, " +
                     "s_src.station_code AS src_code, s_src.station_name AS src_name, " +
                     "s_dst.station_code AS dst_code, s_dst.station_name AS dst_name, " +
                     "r_src.stop_number AS src_stop, r_dst.stop_number AS dst_stop, " +
                     "r_src.departure_time, r_dst.arrival_time, " +
                     "TIMESTAMPDIFF(MINUTE, " +
                     "  CONCAT(DATE_ADD(sc.journey_date, INTERVAL (r_src.day_number - 1) DAY), ' ', COALESCE(r_src.departure_time, r_src.arrival_time)), " +
                     "  CONCAT(DATE_ADD(sc.journey_date, INTERVAL (r_dst.day_number - 1) DAY), ' ', COALESCE(r_dst.arrival_time, r_dst.departure_time))" +
                     ") AS duration_minutes " +
                     "FROM schedules sc " +
                     "INNER JOIN trains t ON sc.train_id = t.train_id " +
                     "INNER JOIN train_routes r_src ON t.train_id = r_src.train_id AND r_src.station_id = ? " +
                     "INNER JOIN train_routes r_dst ON t.train_id = r_dst.train_id AND r_dst.station_id = ? " +
                     "INNER JOIN stations s_src ON r_src.station_id = s_src.station_id " +
                     "INNER JOIN stations s_dst ON r_dst.station_id = s_dst.station_id " +
                     "WHERE t.active = 1 " +
                     "  AND sc.journey_date = ? " +
                     "  AND sc.schedule_status <> 'CANCELLED' " +
                     "  AND r_src.stop_number < r_dst.stop_number " +
                     "ORDER BY r_src.departure_time ASC";

        List<TrainSearchResult> results = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, sourceStationId);
            ps.setInt(2, destStationId);
            ps.setDate(3, Date.valueOf(journeyDate));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TrainSearchResult item = new TrainSearchResult();
                    int scheduleId = rs.getInt("schedule_id");
                    int trainId = rs.getInt("train_id");
                    String trainType = rs.getString("train_type");
                    int srcStop = rs.getInt("src_stop");
                    int dstStop = rs.getInt("dst_stop");
                    int durMin = rs.getInt("duration_minutes");

                    item.setScheduleId(scheduleId);
                    item.setTrainId(trainId);
                    item.setTrainNumber(rs.getString("train_number"));
                    item.setTrainName(rs.getString("train_name"));
                    item.setTrainType(trainType);
                    item.setJourneyDate(rs.getDate("journey_date").toString());
                    item.setScheduleStatus(rs.getString("schedule_status"));
                    item.setSourceStationId(sourceStationId);
                    item.setSourceCode(rs.getString("src_code"));
                    item.setSourceName(rs.getString("src_name"));
                    item.setDestinationStationId(destStationId);
                    item.setDestinationCode(rs.getString("dst_code"));
                    item.setDestinationName(rs.getString("dst_name"));
                    item.setSrcStop(srcStop);
                    item.setDstStop(dstStop);
                    Time dep = rs.getTime("departure_time");
                    Time arr = rs.getTime("arrival_time");
                    item.setDepartureTime(dep != null ? dep.toString().substring(0, 5) : "--:--");
                    item.setArrivalTime(arr != null ? arr.toString().substring(0, 5) : "--:--");
                    item.setDurationMinutes(durMin);
                    item.setDurationFormatted((durMin / 60) + "h " + (durMin % 60) + "m");

                    List<TrainAvailability> avails = new AvailabilityDAO().getAvailabilityBySchedule(
                            conn, scheduleId, trainId, trainType, item.getScheduleStatus(), srcStop, dstStop);
                    List<TrainSearchResult.ClassAvailability> classes = new ArrayList<>();
                    for (TrainAvailability a : avails) {
                        classes.add(new TrainSearchResult.ClassAvailability(
                                a.getCoachType(), a.getAvailableSeats(), a.getTotalSeats(), a.getFare(), a.getBookingStatus()));
                    }
                    item.setClasses(classes);

                    results.add(item);
                }
            }
        }
        return results;
    }

    private Train mapTrain(ResultSet rs) throws SQLException {
        return new Train(
                rs.getInt("train_id"),
                rs.getString("train_number"),
                rs.getString("train_name"),
                rs.getString("train_type"),
                rs.getInt("active") == 1
        );
    }

    private static String normalizeTime(String time) {
        String t = time.trim();
        return t.length() == 5 ? t + ":00" : t;
    }

    private static String resolveSeatType(String coachType, int seatNumber) {
        if ("CC".equalsIgnoreCase(coachType) || "EC".equalsIgnoreCase(coachType)) {
            int mod = seatNumber % 3;
            if (mod == 1) return "WINDOW";
            if (mod == 2) return "MIDDLE_CHAIR";
            return "AISLE";
        }
        int mod = seatNumber % 8;
        if (mod == 1 || mod == 4) return "LOWER";
        if (mod == 2 || mod == 5) return "MIDDLE";
        if (mod == 3 || mod == 6) return "UPPER";
        if (mod == 7) return "SIDE_LOWER";
        return "SIDE_UPPER";
    }
}
