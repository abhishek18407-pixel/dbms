package service;

import dao.BookingDAO;
import dao.PaymentDAO;
import model.BookingDetails;
import model.Payment;
import util.ValidationUtil;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Business logic and validation for simulated payment processing and user payment history.
 */
public class PaymentService {

    private final PaymentDAO paymentDAO;
    private final BookingDAO bookingDAO;

    public PaymentService() {
        this(new PaymentDAO(), new BookingDAO());
    }

    public PaymentService(PaymentDAO paymentDAO, BookingDAO bookingDAO) {
        this.paymentDAO = paymentDAO;
        this.bookingDAO = bookingDAO;
    }

    public Map<String, Object> processSimulatedPayment(
            int bookingId,
            int requestingUserId,
            boolean isAdmin,
            String paymentMethod,
            String simulatedOutcome) throws SQLException {

        if (requestingUserId <= 0) {
            throw new SecurityException("Authentication required.");
        }
        if (bookingId <= 0) {
            throw new IllegalArgumentException("Valid booking ID is required.");
        }
        if (!ValidationUtil.isValidPaymentMethod(paymentMethod)) {
            throw new IllegalArgumentException("Invalid payment method. Choose UPI, CARD, or NET_BANKING.");
        }
        String outcome = ValidationUtil.isBlank(simulatedOutcome) ? "SUCCESS" : simulatedOutcome.trim().toUpperCase();
        if (!"SUCCESS".equals(outcome) && !"FAILED".equals(outcome)) {
            throw new IllegalArgumentException("Simulated outcome must be SUCCESS or FAILED.");
        }

        Payment payment = paymentDAO.processPaymentTransaction(
                bookingId, requestingUserId, isAdmin, paymentMethod, outcome);
        BookingDetails updatedBooking = bookingDAO.getBookingDetailsById(bookingId);

        Map<String, Object> result = new HashMap<>();
        result.put("payment", payment);
        result.put("booking", updatedBooking);
        return result;
    }

    public List<Map<String, Object>> getUserPaymentHistory(int userId) throws SQLException {
        if (userId <= 0) {
            throw new SecurityException("Authentication required.");
        }
        return paymentDAO.getPaymentsByUserId(userId);
    }
}
