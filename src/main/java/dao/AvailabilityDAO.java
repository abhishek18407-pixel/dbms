package dao;

import model.TrainAvailability;
import util.DBConnection;
import util.FareCalculator;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Queries real-time seat availability per journey schedule and travel class from MySQL.
 */
public class AvailabilityDAO {

    public List<TrainAvailability> getAvailabilityBySchedule(
            int scheduleId, int trainId, String trainType, String scheduleStatus, int srcStop, int dstStop)
            throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return getAvailabilityBySchedule(conn, scheduleId, trainId, trainType, scheduleStatus, srcStop, dstStop);
        }
    }

    public List<TrainAvailability> getAvailabilityBySchedule(
            Connection conn, int scheduleId, int trainId, String trainType, String scheduleStatus, int srcStop, int dstStop)
            throws SQLException {
        String sql = "SELECT c.coach_type, COUNT(st.seat_id) AS total_seats, " +
                     "COUNT(sr.reservation_id) AS booked_seats, " +
                     "(COUNT(st.seat_id) - COUNT(sr.reservation_id)) AS available_seats " +
                     "FROM coaches c " +
                     "INNER JOIN seats st ON c.coach_id = st.coach_id " +
                     "LEFT JOIN seat_reservations sr " +
                     "  ON sr.schedule_id = ? AND sr.seat_id = st.seat_id AND sr.reservation_status = 'BOOKED' " +
                     "WHERE c.train_id = ? " +
                     "GROUP BY c.coach_type " +
                     "ORDER BY FIELD(c.coach_type, '1A', 'EC', '2A', '3A', 'CC', 'SL')";

        List<TrainAvailability> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, scheduleId);
            ps.setInt(2, trainId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String coachType = rs.getString("coach_type");
                    int total = rs.getInt("total_seats");
                    int booked = rs.getInt("booked_seats");
                    int avail = rs.getInt("available_seats");
                    BigDecimal fare = FareCalculator.calculateFarePerPassenger(coachType, trainType, srcStop, dstStop);
                    String status = resolveBookingStatus(avail, scheduleStatus);
                    list.add(new TrainAvailability(scheduleId, trainId, coachType, total, booked, avail, fare, status));
                }
            }
        }
        return list;
    }

    public TrainAvailability getAvailabilityForScheduleAndClass(
            int scheduleId, String coachType, int srcStationId, int dstStationId) throws SQLException {
        String sql = "SELECT sc.train_id, sc.journey_date, sc.schedule_status, t.train_number, t.train_name, t.train_type, " +
                     "r_src.stop_number AS src_stop, r_dst.stop_number AS dst_stop, " +
                     "COUNT(st.seat_id) AS total_seats, COUNT(sr.reservation_id) AS booked_seats, " +
                     "(COUNT(st.seat_id) - COUNT(sr.reservation_id)) AS available_seats " +
                     "FROM schedules sc " +
                     "INNER JOIN trains t ON sc.train_id = t.train_id " +
                     "INNER JOIN train_routes r_src ON t.train_id = r_src.train_id AND r_src.station_id = ? " +
                     "INNER JOIN train_routes r_dst ON t.train_id = r_dst.train_id AND r_dst.station_id = ? " +
                     "INNER JOIN coaches c ON t.train_id = c.train_id AND c.coach_type = ? " +
                     "INNER JOIN seats st ON c.coach_id = st.coach_id " +
                     "LEFT JOIN seat_reservations sr " +
                     "  ON sr.schedule_id = sc.schedule_id AND sr.seat_id = st.seat_id AND sr.reservation_status = 'BOOKED' " +
                     "WHERE sc.schedule_id = ? AND r_src.stop_number < r_dst.stop_number " +
                     "GROUP BY sc.train_id, sc.journey_date, sc.schedule_status, t.train_number, t.train_name, t.train_type, r_src.stop_number, r_dst.stop_number";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, srcStationId);
            ps.setInt(2, dstStationId);
            ps.setString(3, coachType.trim().toUpperCase());
            ps.setInt(4, scheduleId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                int avail = rs.getInt("available_seats");
                String schedStatus = rs.getString("schedule_status");
                BigDecimal fare = FareCalculator.calculateFarePerPassenger(
                        coachType, rs.getString("train_type"), rs.getInt("src_stop"), rs.getInt("dst_stop"));

                TrainAvailability ta = new TrainAvailability(
                        scheduleId,
                        rs.getInt("train_id"),
                        coachType.trim().toUpperCase(),
                        rs.getInt("total_seats"),
                        rs.getInt("booked_seats"),
                        avail,
                        fare,
                        resolveBookingStatus(avail, schedStatus)
                );
                ta.setTrainNumber(rs.getString("train_number"));
                ta.setTrainName(rs.getString("train_name"));
                ta.setJourneyDate(rs.getDate("journey_date").toString());
                return ta;
            }
        }
    }

    public static String resolveBookingStatus(int availableSeats, String scheduleStatus) {
        if ("CANCELLED".equalsIgnoreCase(scheduleStatus)) {
            return "CANCELLED";
        }
        if (availableSeats <= 0) {
            return "WAITLIST";
        }
        if (availableSeats <= 3) {
            return "LIMITED";
        }
        return "AVAILABLE";
    }
}
