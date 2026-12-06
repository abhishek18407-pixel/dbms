package dao;

import model.Payment;
import util.DBConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC DAO for simulated payment processing, duplicate payment prevention,
 * booking status updates, and user payment history retrieval.
 */
public class PaymentDAO {

    protected Connection openConnection() throws SQLException {
        return DBConnection.getConnection();
    }

    /**
     * Processes a simulated payment transaction atomically:
     * 1. Locks the booking row FOR UPDATE and checks ownership.
     * 2. Rejects cancelled bookings and prevents duplicate SUCCESS payments.
     * 3. Reads authoritative total_fare from MySQL (never trusting frontend amounts).
     * 4. Records SUCCESS or FAILED payment with a unique transaction_id.
     * 5. Updates bookings.booking_status to CONFIRMED when payment succeeds.
     */
    public Payment processPaymentTransaction(
            int bookingId,
            int requestingUserId,
            boolean isAdmin,
            String paymentMethod,
            String simulatedOutcome) throws SQLException {

        Connection conn = null;
        try {
            conn = openConnection();
            conn.setAutoCommit(false);

            String lockBookingSql =
                    "SELECT user_id, total_fare, booking_status FROM bookings WHERE booking_id = ? FOR UPDATE";
            int ownerId;
            BigDecimal authoritativeAmount;
            String bookingStatus;

            try (PreparedStatement ps = conn.prepareStatement(lockBookingSql)) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Booking not found.");
                    }
                    ownerId = rs.getInt("user_id");
                    authoritativeAmount = rs.getBigDecimal("total_fare");
                    bookingStatus = rs.getString("booking_status");
                }
            }

            if (!isAdmin && ownerId != requestingUserId) {
                throw new SecurityException("You are not authorized to pay for this booking.");
            }
            if ("CANCELLED".equalsIgnoreCase(bookingStatus)) {
                throw new IllegalStateException("Cannot pay for a cancelled booking.");
            }

            String dupCheckSql =
                    "SELECT COUNT(*) FROM payments WHERE booking_id = ? AND payment_status = 'SUCCESS'";
            try (PreparedStatement ps = conn.prepareStatement(dupCheckSql)) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        throw new IllegalStateException("Payment has already been completed for this booking.");
                    }
                }
            }

            String method = paymentMethod.trim().toUpperCase();
            String finalStatus = "FAILED".equalsIgnoreCase(simulatedOutcome) ? "FAILED" : "SUCCESS";
            String txnId = "TXN-" + method.substring(0, Math.min(3, method.length()))
                    + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

            String insertPaymentSql =
                    "INSERT INTO payments (booking_id, amount, payment_method, payment_status, transaction_id) " +
                    "VALUES (?, ?, ?, ?, ?)";
            int paymentId;
            try (PreparedStatement ps = conn.prepareStatement(insertPaymentSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, bookingId);
                ps.setBigDecimal(2, authoritativeAmount);
                ps.setString(3, method);
                ps.setString(4, finalStatus);
                ps.setString(5, txnId);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Failed to retrieve generated payment_id.");
                    }
                    paymentId = keys.getInt(1);
                }
            }

            if ("SUCCESS".equals(finalStatus)) {
                String confirmSql = "UPDATE bookings SET booking_status = 'CONFIRMED' WHERE booking_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(confirmSql)) {
                    ps.setInt(1, bookingId);
                    ps.executeUpdate();
                }
            }

            conn.commit();

            Payment payment = new Payment();
            payment.setPaymentId(paymentId);
            payment.setBookingId(bookingId);
            payment.setAmount(authoritativeAmount);
            payment.setPaymentMethod(method);
            payment.setPaymentStatus(finalStatus);
            payment.setTransactionId(txnId);
            return payment;
        } catch (SQLException | RuntimeException ex) {
            DBConnection.rollbackQuietly(conn);
            throw ex;
        } finally {
            DBConnection.resetAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public List<Map<String, Object>> getPaymentsByUserId(int userId) throws SQLException {
        String sql = "SELECT p.payment_id, p.booking_id, b.pnr, b.booking_status, " +
                     "t.train_number, t.train_name, s.journey_date, " +
                     "p.amount, p.payment_method, p.payment_status, p.transaction_id, p.payment_date " +
                     "FROM payments p " +
                     "INNER JOIN bookings b ON p.booking_id = b.booking_id " +
                     "INNER JOIN schedules s ON b.schedule_id = s.schedule_id " +
                     "INNER JOIN trains t ON s.train_id = t.train_id " +
                     "WHERE b.user_id = ? " +
                     "ORDER BY p.payment_date DESC, p.payment_id DESC";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new HashMap<>();
                    row.put("paymentId", rs.getInt("payment_id"));
                    row.put("bookingId", rs.getInt("booking_id"));
                    row.put("pnr", rs.getString("pnr"));
                    row.put("bookingStatus", rs.getString("booking_status"));
                    row.put("trainNumber", rs.getString("train_number"));
                    row.put("trainName", rs.getString("train_name"));
                    row.put("journeyDate", rs.getDate("journey_date").toString());
                    row.put("amount", rs.getBigDecimal("amount"));
                    row.put("paymentMethod", rs.getString("payment_method"));
                    row.put("paymentStatus", rs.getString("payment_status"));
                    row.put("transactionId", rs.getString("transaction_id"));
                    row.put("paymentDate", rs.getTimestamp("payment_date"));
                    rows.add(row);
                }
            }
        }
        return rows;
    }
}
