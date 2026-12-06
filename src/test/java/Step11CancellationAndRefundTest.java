import dao.BookingDAO;
import dao.CancellationDAO;
import dao.RefundDAO;
import model.BookingDetails;
import model.Cancellation;
import model.Passenger;
import model.Refund;
import org.junit.Test;
import service.CancellationService;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Step 11 test suite verifying ticket cancellation, refund capping,
 * refund SUCCESS/FAILED/PENDING retry, duplicate refund prevention,
 * seat release count, and unauthorized access blocking.
 */
public class Step11CancellationAndRefundTest {

    private static class InMemoryCancelRefundEnv {
        final Map<Integer, BookingDetails> bookings = new HashMap<>();
        final Map<Integer, Refund> refunds = new HashMap<>();
        final AtomicInteger availableSeats = new AtomicInteger(9);
        int cancelSeq = 1;
        int refundSeq = 1;

        InMemoryCancelRefundEnv() {
            BookingDetails b = new BookingDetails();
            b.setBookingId(50);
            b.setUserId(2);
            b.setPnr("7788990011");
            b.setBookingStatus("CONFIRMED");
            b.setScheduleStatus("ON_TIME");
            b.setJourneyDate(LocalDate.now().plusDays(3).toString());
            b.setDepartureTime("09:00");
            b.setTotalFare(new BigDecimal("1000.00"));
            b.setPaymentStatus("SUCCESS");
            b.setTransactionId("TXN-UPI-TEST50");

            Passenger p = new Passenger();
            p.setPassengerName("Rahul Sharma");
            p.setCoachNumber("B1");
            p.setCoachType("3A");
            p.setSeatNumber(1);
            p.setReservationStatus("BOOKED");
            b.setPassengers(List.of(p));

            bookings.put(50, b);
        }

        BookingDAO bookingDAO() {
            return new BookingDAO() {
                @Override
                public BookingDetails getBookingDetailsById(int bookingId) {
                    return bookings.get(bookingId);
                }
            };
        }

        CancellationDAO cancellationDAO() {
            return new CancellationDAO() {
                @Override
                public Cancellation cancelBookingTransaction(
                        int bookingId, int requestingUserId, boolean isAdmin, String reason, String outcome) {
                    BookingDetails b = bookings.get(bookingId);
                    if (b == null) throw new IllegalArgumentException("Booking not found.");
                    if (!isAdmin && b.getUserId() != requestingUserId) {
                        throw new SecurityException("You are not authorized to cancel this booking.");
                    }
                    if ("CANCELLED".equals(b.getBookingStatus())) {
                        throw new IllegalStateException("This booking has already been cancelled.");
                    }

                    BigDecimal paid = "SUCCESS".equals(b.getPaymentStatus()) ? b.getTotalFare() : BigDecimal.ZERO;
                    BigDecimal refundAmt = paid.multiply(new BigDecimal("0.90")).setScale(2);
                    if (refundAmt.compareTo(paid) > 0) refundAmt = paid;
                    BigDecimal charge = paid.subtract(refundAmt);

                    b.setBookingStatus("CANCELLED");
                    b.getPassengers().get(0).setReservationStatus("CANCELLED");
                    availableSeats.incrementAndGet();

                    b.setRefundAmount(refundAmt);
                    b.setCancellationCharge(charge);
                    b.setCancellationReason(reason);
                    b.setRefundTransactionId("RFD-TEST-" + refundSeq);
                    b.setRefundStatus("FAILED".equalsIgnoreCase(outcome) ? "FAILED"
                            : ("PENDING".equalsIgnoreCase(outcome) ? "PENDING" : "SUCCESS"));

                    Refund r = new Refund();
                    r.setRefundId(refundSeq++);
                    r.setBookingId(bookingId);
                    r.setRefundAmount(refundAmt);
                    r.setCancellationCharge(charge);
                    r.setRefundTransactionId(b.getRefundTransactionId());
                    r.setRefundStatus(b.getRefundStatus());
                    refunds.put(bookingId, r);

                    Cancellation c = new Cancellation();
                    c.setCancellationId(cancelSeq++);
                    c.setBookingId(bookingId);
                    c.setRefundAmount(refundAmt);
                    c.setCancellationReason(reason);
                    return c;
                }
            };
        }

        RefundDAO refundDAO() {
            return new RefundDAO() {
                @Override
                public Refund retrySimulatedRefund(int bookingId, int userId, boolean isAdmin, String outcome) {
                    BookingDetails b = bookings.get(bookingId);
                    Refund r = refunds.get(bookingId);
                    if (r == null || b == null) throw new IllegalArgumentException("No refund record found.");
                    if (!isAdmin && b.getUserId() != userId) throw new SecurityException("Unauthorized.");
                    if ("SUCCESS".equals(r.getRefundStatus())) {
                        throw new IllegalStateException("Refund has already succeeded.");
                    }
                    r.setRefundStatus("FAILED".equalsIgnoreCase(outcome) ? "FAILED" : "SUCCESS");
                    r.setRefundTransactionId("RFD-RETRY-01");
                    b.setRefundStatus(r.getRefundStatus());
                    b.setRefundTransactionId(r.getRefundTransactionId());
                    return r;
                }
            };
        }
    }

    @Test
    public void testSuccessfulCancellationPreservesPaymentAndRestoresSeat() throws SQLException {
        InMemoryCancelRefundEnv env = new InMemoryCancelRefundEnv();
        CancellationService svc = new CancellationService(env.bookingDAO(), env.cancellationDAO(), env.refundDAO());

        BookingDetails after = svc.cancelBooking(50, 2, false, "Plan changed", "SUCCESS");
        assertEquals("CANCELLED", after.getBookingStatus());
        assertEquals("SUCCESS", after.getPaymentStatus()); // Preserved payment history
        assertEquals("SUCCESS", after.getRefundStatus());
        assertEquals(new BigDecimal("900.00"), after.getRefundAmount());
        assertEquals(new BigDecimal("100.00"), after.getCancellationCharge());
        assertEquals("CANCELLED", after.getPassengers().get(0).getReservationStatus());
        assertEquals(10, env.availableSeats.get());
    }

    @Test(expected = IllegalStateException.class)
    public void testDuplicateCancellationBlocked() throws SQLException {
        InMemoryCancelRefundEnv env = new InMemoryCancelRefundEnv();
        CancellationService svc = new CancellationService(env.bookingDAO(), env.cancellationDAO(), env.refundDAO());

        svc.cancelBooking(50, 2, false, "First cancel", "SUCCESS");
        svc.cancelBooking(50, 2, false, "Duplicate cancel", "SUCCESS");
    }

    @Test
    public void testRefundFailureAndRetryAndDuplicateRefundBlocked() throws SQLException {
        InMemoryCancelRefundEnv env = new InMemoryCancelRefundEnv();
        CancellationService svc = new CancellationService(env.bookingDAO(), env.cancellationDAO(), env.refundDAO());

        BookingDetails cancelled = svc.cancelBooking(50, 2, false, "Emergency", "FAILED");
        assertEquals("FAILED", cancelled.getRefundStatus());

        BookingDetails retried = svc.retryRefund(50, 2, false, "SUCCESS");
        assertEquals("SUCCESS", retried.getRefundStatus());
        assertEquals("RFD-RETRY-01", retried.getRefundTransactionId());

        try {
            svc.retryRefund(50, 2, false, "SUCCESS");
            fail("Expected IllegalStateException when retrying already-succeeded refund");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("already succeeded"));
        }
    }

    @Test(expected = SecurityException.class)
    public void testUnauthorizedCancellationBlocked() throws SQLException {
        InMemoryCancelRefundEnv env = new InMemoryCancelRefundEnv();
        CancellationService svc = new CancellationService(env.bookingDAO(), env.cancellationDAO(), env.refundDAO());

        svc.cancelBooking(50, 999, false, "Malicious cancel", "SUCCESS");
    }
}
