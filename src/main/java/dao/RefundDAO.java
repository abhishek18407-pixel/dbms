package dao;

import model.Refund;
import util.DBConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * JDBC DAO for reading and retrying simulated refund records while preventing duplicate refunds.
 */
public class RefundDAO {

    protected Connection openConnection() throws SQLException {
        return DBConnection.getConnection();
    }

    public Refund getByBookingId(int bookingId) throws SQLException {
        String sql = "SELECT refund_id, cancellation_id, booking_id, payment_id, refund_amount, " +
                     "cancellation_charge, refund_transaction_id, refund_status, refund_date " +
                     "FROM refunds WHERE booking_id = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Retries a PENDING or FAILED simulated refund inside a JDBC transaction.
     * Prevents duplicate refunds if status is already SUCCESS and caps refund <= original payment.
     */
    public Refund retrySimulatedRefund(
            int bookingId, int requestingUserId, boolean isAdmin, String simulatedOutcome) throws SQLException {
        Connection conn = null;
        try {
            conn = openConnection();
            conn.setAutoCommit(false);

            String lockSql =
                    "SELECT r.refund_id, r.cancellation_id, r.payment_id, r.refund_amount, r.cancellation_charge, " +
                    "       r.refund_status, b.user_id, p.amount AS paid_amount " +
                    "FROM refunds r " +
                    "INNER JOIN bookings b ON r.booking_id = b.booking_id " +
                    "LEFT JOIN payments p ON r.payment_id = p.payment_id " +
                    "WHERE r.booking_id = ? FOR UPDATE";

            int refundId;
            int ownerId;
            String currentStatus;
            BigDecimal refundAmount;
            BigDecimal paidAmount;

            try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("No refund record found for this booking.");
                    }
                    refundId = rs.getInt("refund_id");
                    ownerId = rs.getInt("user_id");
                    currentStatus = rs.getString("refund_status");
                    refundAmount = rs.getBigDecimal("refund_amount");
                    paidAmount = rs.getBigDecimal("paid_amount");
                }
            }

            if (!isAdmin && ownerId != requestingUserId) {
                throw new SecurityException("You are not authorized to manage this refund.");
            }
            if ("SUCCESS".equalsIgnoreCase(currentStatus)) {
                throw new IllegalStateException("Refund has already succeeded. Duplicate refunds are blocked.");
            }
            if (paidAmount != null && refundAmount.compareTo(paidAmount) > 0) {
                throw new IllegalStateException("Refund amount cannot exceed the original payment amount.");
            }

            String nextStatus = "FAILED".equalsIgnoreCase(simulatedOutcome) ? "FAILED" : "SUCCESS";
            String newTxnId = "RFD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();

            String updateSql =
                    "UPDATE refunds SET refund_status = ?, refund_transaction_id = ?, refund_date = CURRENT_TIMESTAMP " +
                    "WHERE refund_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, nextStatus);
                ps.setString(2, newTxnId);
                ps.setInt(3, refundId);
                ps.executeUpdate();
            }

            conn.commit();
            return getByBookingId(bookingId);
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

    private Refund mapRow(ResultSet rs) throws SQLException {
        Refund r = new Refund();
        r.setRefundId(rs.getInt("refund_id"));
        r.setCancellationId(rs.getInt("cancellation_id"));
        r.setBookingId(rs.getInt("booking_id"));
        int payId = rs.getInt("payment_id");
        r.setPaymentId(rs.wasNull() ? null : payId);
        r.setRefundAmount(rs.getBigDecimal("refund_amount"));
        r.setCancellationCharge(rs.getBigDecimal("cancellation_charge"));
        r.setRefundTransactionId(rs.getString("refund_transaction_id"));
        r.setRefundStatus(rs.getString("refund_status"));
        r.setRefundDate(rs.getTimestamp("refund_date"));
        return r;
    }
}
