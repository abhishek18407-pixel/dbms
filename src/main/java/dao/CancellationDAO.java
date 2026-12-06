package dao;

import model.Cancellation;
import util.DBConnection;
import util.FareCalculator;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * DAO handling transactional ticket cancellation, eligibility validation,
 * seat restoration, cancellation logging, and simulated refund recording.
 */
public class CancellationDAO {

    protected Connection openConnection() throws SQLException {
        return DBConnection.getConnection();
    }

    public Cancellation getByBookingId(int bookingId) throws SQLException {
        String sql = "SELECT cancellation_id, booking_id, cancellation_date, refund_amount, cancellation_reason " +
                     "FROM cancellations WHERE booking_id = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Cancellation c = new Cancellation();
                c.setCancellationId(rs.getInt("cancellation_id"));
                c.setBookingId(rs.getInt("booking_id"));
                c.setCancellationDate(rs.getTimestamp("cancellation_date"));
                c.setRefundAmount(rs.getBigDecimal("refund_amount"));
                c.setCancellationReason(rs.getString("cancellation_reason"));
                return c;
            }
        }
    }

    public Cancellation cancelBookingTransaction(
            int bookingId, int requestingUserId, boolean isAdmin, String reason) throws SQLException {
        return cancelBookingTransaction(bookingId, requestingUserId, isAdmin, reason, "SUCCESS");
    }

    /**
     * Cancels an eligible booking atomically:
     * 1. Locks the booking row FOR UPDATE.
     * 2. Verifies ownership and cancellation eligibility (not already cancelled, not past/departed).
     * 3. Reads original SUCCESS payment (if any) and caps refund <= original payment.
     * 4. Releases booked seat_reservations exactly once.
     * 5. Updates booking_status to CANCELLED while preserving original payment history.
     * 6. Inserts cancellation record and refund record (PENDING / SUCCESS / FAILED).
     */
    public Cancellation cancelBookingTransaction(
            int bookingId, int requestingUserId, boolean isAdmin, String reason, String simulatedRefundOutcome)
            throws SQLException {
        Connection conn = null;
        try {
            conn = openConnection();
            conn.setAutoCommit(false);

            String lockBookingSql =
                    "SELECT b.user_id, b.booking_status, b.total_fare, s.journey_date, s.schedule_status, " +
                    "       r_src.departure_time " +
                    "FROM bookings b " +
                    "INNER JOIN schedules s ON b.schedule_id = s.schedule_id " +
                    "LEFT JOIN train_routes r_src ON s.train_id = r_src.train_id AND r_src.station_id = b.source_station_id " +
                    "WHERE b.booking_id = ? FOR UPDATE";

            int ownerId;
            String currentStatus;
            LocalDate journeyDate;
            String scheduleStatus;
            LocalTime depTime = null;

            try (PreparedStatement ps = conn.prepareStatement(lockBookingSql)) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Booking not found.");
                    }
                    ownerId = rs.getInt("user_id");
                    currentStatus = rs.getString("booking_status");
                    journeyDate = rs.getDate("journey_date").toLocalDate();
                    scheduleStatus = rs.getString("schedule_status");
                    Time t = rs.getTime("departure_time");
                    if (t != null) {
                        depTime = t.toLocalTime();
                    }
                }
            }

            if (!isAdmin && ownerId != requestingUserId) {
                throw new SecurityException("You are not authorized to cancel this booking.");
            }
            if ("CANCELLED".equalsIgnoreCase(currentStatus)) {
                throw new IllegalStateException("This booking has already been cancelled.");
            }
            if ("DEPARTED".equalsIgnoreCase(scheduleStatus) || journeyDate.isBefore(LocalDate.now())) {
                throw new IllegalStateException("Cannot cancel a completed or past journey.");
            }

            // Look up original SUCCESS payment (preserving payment history)
            Integer paymentId = null;
            BigDecimal paidAmount = BigDecimal.ZERO;
            String paySql =
                    "SELECT payment_id, amount FROM payments " +
                    "WHERE booking_id = ? AND payment_status IN ('SUCCESS', 'REFUNDED') " +
                    "ORDER BY payment_id DESC LIMIT 1";
            try (PreparedStatement ps = conn.prepareStatement(paySql)) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        paymentId = rs.getInt("payment_id");
                        paidAmount = rs.getBigDecimal("amount");
                    }
                }
            }

            BigDecimal refundAmount = BigDecimal.ZERO;
            BigDecimal cancellationCharge = BigDecimal.ZERO;
            if (paidAmount.compareTo(BigDecimal.ZERO) > 0) {
                refundAmount = FareCalculator.calculateRefundAmount(paidAmount, journeyDate, depTime);
                if (refundAmount.compareTo(paidAmount) > 0) {
                    refundAmount = paidAmount;
                }
                cancellationCharge = paidAmount.subtract(refundAmount);
            }

            // Release seats exactly once
            String releaseSeatsSql =
                    "UPDATE seat_reservations sr " +
                    "INNER JOIN passengers p ON sr.passenger_id = p.passenger_id " +
                    "SET sr.reservation_status = 'CANCELLED' " +
                    "WHERE p.booking_id = ? AND sr.reservation_status = 'BOOKED'";
            try (PreparedStatement ps = conn.prepareStatement(releaseSeatsSql)) {
                ps.setInt(1, bookingId);
                ps.executeUpdate();
            }

            // Update booking status to CANCELLED (payment history remains preserved)
            String updateBookingSql = "UPDATE bookings SET booking_status = 'CANCELLED' WHERE booking_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateBookingSql)) {
                ps.setInt(1, bookingId);
                ps.executeUpdate();
            }

            String cleanReason = (reason != null && !reason.trim().isEmpty()) ? reason.trim() : "Cancelled by user";
            String insertCancelSql =
                    "INSERT INTO cancellations (booking_id, refund_amount, cancellation_reason) VALUES (?, ?, ?)";
            int cancellationId;
            try (PreparedStatement ps = conn.prepareStatement(insertCancelSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, bookingId);
                ps.setBigDecimal(2, refundAmount);
                ps.setString(3, cleanReason);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Failed to retrieve generated cancellation_id.");
                    }
                    cancellationId = keys.getInt(1);
                }
            }

            String normalizedOutcome = normalizeRefundStatus(simulatedRefundOutcome, paidAmount);
            String refundTxnId = "RFD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
            String insertRefundSql =
                    "INSERT INTO refunds (cancellation_id, booking_id, payment_id, refund_amount, cancellation_charge, refund_transaction_id, refund_status) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertRefundSql)) {
                ps.setInt(1, cancellationId);
                ps.setInt(2, bookingId);
                if (paymentId != null) {
                    ps.setInt(3, paymentId);
                } else {
                    ps.setNull(3, Types.INTEGER);
                }
                ps.setBigDecimal(4, refundAmount);
                ps.setBigDecimal(5, cancellationCharge);
                ps.setString(6, refundTxnId);
                ps.setString(7, normalizedOutcome);
                ps.executeUpdate();
            }

            conn.commit();

            Cancellation c = new Cancellation();
            c.setCancellationId(cancellationId);
            c.setBookingId(bookingId);
            c.setRefundAmount(refundAmount);
            c.setCancellationReason(cleanReason);
            return c;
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

    private String normalizeRefundStatus(String outcome, BigDecimal paidAmount) {
        if (paidAmount == null || paidAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return "SUCCESS";
        }
        if ("FAILED".equalsIgnoreCase(outcome)) return "FAILED";
        if ("PENDING".equalsIgnoreCase(outcome)) return "PENDING";
        return "SUCCESS";
    }
}
