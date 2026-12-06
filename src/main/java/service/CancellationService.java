package service;

import dao.BookingDAO;
import dao.CancellationDAO;
import dao.RefundDAO;
import model.BookingDetails;
import util.FareCalculator;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Service handling booking ownership verification, cancellation eligibility checks,
 * configurable cancellation charges & refundable calculation, cancellation execution,
 * and simulated refund retry.
 */
public class CancellationService {

    private static final String POLICY_DESCRIPTION =
            "Configurable Project Policy: 90% refund (10% charge) >= 48h before departure, " +
            "75% refund (25% charge) >= 12h before departure, 50% refund (50% charge) < 12h before departure.";

    private final BookingDAO bookingDAO;
    private final CancellationDAO cancellationDAO;
    private final RefundDAO refundDAO;

    public CancellationService() {
        this(new BookingDAO(), new CancellationDAO(), new RefundDAO());
    }

    public CancellationService(BookingDAO bookingDAO, CancellationDAO cancellationDAO) {
        this(bookingDAO, cancellationDAO, new RefundDAO());
    }

    public CancellationService(BookingDAO bookingDAO, CancellationDAO cancellationDAO, RefundDAO refundDAO) {
        this.bookingDAO = bookingDAO;
        this.cancellationDAO = cancellationDAO;
        this.refundDAO = refundDAO;
    }

    public Map<String, Object> checkEligibility(int bookingId, int requestingUserId, boolean isAdmin)
            throws SQLException {
        if (bookingId <= 0) {
            throw new IllegalArgumentException("Valid booking ID is required.");
        }
        BookingDetails booking = bookingDAO.getBookingDetailsById(bookingId);
        if (booking == null) {
            throw new IllegalArgumentException("Booking not found.");
        }
        if (!isAdmin && booking.getUserId() != requestingUserId) {
            throw new SecurityException("You are not authorized to access this booking.");
        }

        boolean eligible = true;
        String eligibilityMessage = "Booking is eligible for cancellation.";
        BigDecimal paidAmount = ("SUCCESS".equalsIgnoreCase(booking.getPaymentStatus())
                || "REFUNDED".equalsIgnoreCase(booking.getPaymentStatus()))
                ? booking.getTotalFare()
                : BigDecimal.ZERO;
        BigDecimal estimatedRefund = BigDecimal.ZERO;
        BigDecimal cancellationCharge = BigDecimal.ZERO;

        LocalDate journeyDate = LocalDate.parse(booking.getJourneyDate());
        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            eligible = false;
            eligibilityMessage = "This booking has already been cancelled.";
        } else if ("DEPARTED".equalsIgnoreCase(booking.getScheduleStatus()) || journeyDate.isBefore(LocalDate.now())) {
            eligible = false;
            eligibilityMessage = "Cannot cancel a completed or past journey.";
        } else if (paidAmount.compareTo(BigDecimal.ZERO) > 0) {
            LocalTime dep = null;
            if (booking.getDepartureTime() != null && booking.getDepartureTime().matches("\\d{2}:\\d{2}")) {
                dep = LocalTime.parse(booking.getDepartureTime());
            }
            estimatedRefund = FareCalculator.calculateRefundAmount(paidAmount, journeyDate, dep);
            if (estimatedRefund.compareTo(paidAmount) > 0) {
                estimatedRefund = paidAmount;
            }
            cancellationCharge = paidAmount.subtract(estimatedRefund);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("eligible", eligible);
        result.put("message", eligibilityMessage);
        result.put("paidAmount", paidAmount);
        result.put("cancellationCharge", cancellationCharge);
        result.put("estimatedRefund", estimatedRefund);
        result.put("policySummary", POLICY_DESCRIPTION);
        result.put("booking", booking);
        return result;
    }

    public BookingDetails cancelBooking(int bookingId, int requestingUserId, boolean isAdmin, String reason)
            throws SQLException {
        return cancelBooking(bookingId, requestingUserId, isAdmin, reason, "SUCCESS");
    }

    public BookingDetails cancelBooking(
            int bookingId, int requestingUserId, boolean isAdmin, String reason, String refundOutcome)
            throws SQLException {
        if (bookingId <= 0) {
            throw new IllegalArgumentException("Valid booking ID is required.");
        }
        cancellationDAO.cancelBookingTransaction(bookingId, requestingUserId, isAdmin, reason, refundOutcome);
        return bookingDAO.getBookingDetailsById(bookingId);
    }

    public BookingDetails retryRefund(
            int bookingId, int requestingUserId, boolean isAdmin, String refundOutcome) throws SQLException {
        if (bookingId <= 0) {
            throw new IllegalArgumentException("Valid booking ID is required.");
        }
        refundDAO.retrySimulatedRefund(bookingId, requestingUserId, isAdmin, refundOutcome);
        return bookingDAO.getBookingDetailsById(bookingId);
    }
}
