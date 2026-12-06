package dao;

import util.DBConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminDAO {

    public Map<String, Object> getDashboardStats() throws SQLException {
        String sql = "SELECT " +
                     "(SELECT COUNT(*) FROM users WHERE role = 'USER') AS total_users, " +
                     "(SELECT COUNT(*) FROM trains) AS total_trains, " +
                     "(SELECT COUNT(*) FROM trains WHERE active = 1) AS active_trains, " +
                     "(SELECT COUNT(*) FROM stations) AS total_stations, " +
                     "(SELECT COUNT(*) FROM bookings) AS total_bookings, " +
                     "(SELECT COUNT(*) FROM bookings WHERE booking_status = 'CONFIRMED') AS confirmed_bookings, " +
                     "(SELECT COUNT(*) FROM bookings WHERE booking_status = 'CANCELLED') AS cancelled_bookings, " +
                     "(COALESCE((SELECT SUM(amount) FROM payments WHERE payment_status IN ('SUCCESS', 'REFUNDED')), 0) " +
                     " - COALESCE((SELECT SUM(refund_amount) FROM cancellations), 0)) AS net_revenue, " +
                     "COALESCE((SELECT SUM(refund_amount) FROM cancellations), 0) AS total_refunds";

        Map<String, Object> stats = new HashMap<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                stats.put("totalUsers", rs.getInt("total_users"));
                stats.put("totalTrains", rs.getInt("total_trains"));
                stats.put("activeTrains", rs.getInt("active_trains"));
                stats.put("totalStations", rs.getInt("total_stations"));
                stats.put("totalBookings", rs.getInt("total_bookings"));
                stats.put("confirmedBookings", rs.getInt("confirmed_bookings"));
                stats.put("cancelledBookings", rs.getInt("cancelled_bookings"));
                stats.put("netRevenue", rs.getBigDecimal("net_revenue"));
                stats.put("totalRefunds", rs.getBigDecimal("total_refunds"));
            }
        }
        return stats;
    }

    public List<Map<String, Object>> getTrainRevenueReport() throws SQLException {
        String sql = "SELECT t.train_id, t.train_number, t.train_name, t.train_type, " +
                     "COUNT(DISTINCT b.booking_id) AS total_bookings, " +
                     "SUM(CASE WHEN b.booking_status = 'CONFIRMED' THEN 1 ELSE 0 END) AS confirmed_bookings, " +
                     "SUM(CASE WHEN b.booking_status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancelled_bookings, " +
                     "COALESCE(SUM(CASE WHEN p.payment_status IN ('SUCCESS', 'REFUNDED') THEN p.amount ELSE 0 END), 0) AS gross_revenue, " +
                     "COALESCE(SUM(c.refund_amount), 0) AS total_refunds, " +
                     "(COALESCE(SUM(CASE WHEN p.payment_status IN ('SUCCESS', 'REFUNDED') THEN p.amount ELSE 0 END), 0) " +
                     " - COALESCE(SUM(c.refund_amount), 0)) AS net_revenue " +
                     "FROM trains t " +
                     "LEFT JOIN schedules s ON t.train_id = s.train_id " +
                     "LEFT JOIN bookings b ON s.schedule_id = b.schedule_id " +
                     "LEFT JOIN payments p ON b.booking_id = p.booking_id " +
                     "LEFT JOIN cancellations c ON b.booking_id = c.booking_id " +
                     "GROUP BY t.train_id, t.train_number, t.train_name, t.train_type " +
                     "ORDER BY net_revenue DESC, total_bookings DESC";

        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new HashMap<>();
                row.put("trainId", rs.getInt("train_id"));
                row.put("trainNumber", rs.getString("train_number"));
                row.put("trainName", rs.getString("train_name"));
                row.put("trainType", rs.getString("train_type"));
                row.put("totalBookings", rs.getInt("total_bookings"));
                row.put("confirmedBookings", rs.getInt("confirmed_bookings"));
                row.put("cancelledBookings", rs.getInt("cancelled_bookings"));
                row.put("grossRevenue", rs.getBigDecimal("gross_revenue"));
                row.put("totalRefunds", rs.getBigDecimal("total_refunds"));
                row.put("netRevenue", rs.getBigDecimal("net_revenue"));
                rows.add(row);
            }
        }
        return rows;
    }

    public List<Map<String, Object>> getAllPayments() throws SQLException {
        String sql = "SELECT p.payment_id, p.booking_id, b.pnr, u.name AS customer_name, p.amount, " +
                     "p.payment_method, p.payment_status, p.transaction_id, p.payment_date " +
                     "FROM payments p " +
                     "INNER JOIN bookings b ON p.booking_id = b.booking_id " +
                     "INNER JOIN users u ON b.user_id = u.user_id " +
                     "ORDER BY p.payment_date DESC";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new HashMap<>();
                row.put("paymentId", rs.getInt("payment_id"));
                row.put("bookingId", rs.getInt("booking_id"));
                row.put("pnr", rs.getString("pnr"));
                row.put("customerName", rs.getString("customer_name"));
                row.put("amount", rs.getBigDecimal("amount"));
                row.put("paymentMethod", rs.getString("payment_method"));
                row.put("paymentStatus", rs.getString("payment_status"));
                row.put("transactionId", rs.getString("transaction_id"));
                row.put("paymentDate", rs.getTimestamp("payment_date"));
                rows.add(row);
            }
        }
        return rows;
    }

    public List<Map<String, Object>> getAllCancellations() throws SQLException {
        String sql = "SELECT c.cancellation_id, c.booking_id, b.pnr, b.booking_status, u.name AS customer_name, " +
                     "t.train_number, t.train_name, s.journey_date, " +
                     "src.station_code AS source_code, dst.station_code AS destination_code, " +
                     "b.total_fare, c.refund_amount, c.cancellation_reason, c.cancellation_date, " +
                     "rfd.cancellation_charge, rfd.refund_transaction_id, rfd.refund_status, " +
                     "(SELECT GROUP_CONCAT(CONCAT(p.passenger_name, ' (', p.age, '/', p.gender, ')') SEPARATOR ', ') " +
                     " FROM passengers p WHERE p.booking_id = b.booking_id) AS passenger_details " +
                     "FROM cancellations c " +
                     "INNER JOIN bookings b ON c.booking_id = b.booking_id " +
                     "INNER JOIN users u ON b.user_id = u.user_id " +
                     "INNER JOIN schedules s ON b.schedule_id = s.schedule_id " +
                     "INNER JOIN trains t ON s.train_id = t.train_id " +
                     "INNER JOIN stations src ON b.source_station_id = src.station_id " +
                     "INNER JOIN stations dst ON b.destination_station_id = dst.station_id " +
                     "LEFT JOIN refunds rfd ON b.booking_id = rfd.booking_id " +
                     "ORDER BY c.cancellation_date DESC";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new HashMap<>();
                row.put("cancellationId", rs.getInt("cancellation_id"));
                row.put("bookingId", rs.getInt("booking_id"));
                row.put("pnr", rs.getString("pnr"));
                row.put("bookingStatus", rs.getString("booking_status"));
                row.put("customerName", rs.getString("customer_name"));
                row.put("passengerDetails", rs.getString("passenger_details"));
                row.put("trainNumber", rs.getString("train_number"));
                row.put("trainName", rs.getString("train_name"));
                row.put("journeyDate", rs.getDate("journey_date").toString());
                row.put("sourceCode", rs.getString("source_code"));
                row.put("destinationCode", rs.getString("destination_code"));
                row.put("totalFare", rs.getBigDecimal("total_fare"));
                row.put("refundAmount", rs.getBigDecimal("refund_amount"));
                row.put("cancellationCharge", rs.getBigDecimal("cancellation_charge"));
                row.put("refundTransactionId", rs.getString("refund_transaction_id"));
                row.put("refundStatus", rs.getString("refund_status"));
                row.put("cancellationReason", rs.getString("cancellation_reason"));
                row.put("cancellationDate", rs.getTimestamp("cancellation_date"));
                rows.add(row);
            }
        }
        return rows;
    }
}
