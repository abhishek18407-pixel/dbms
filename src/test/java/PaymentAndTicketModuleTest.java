import dao.BookingDAO;
import dao.PaymentDAO;
import model.BookingDetails;
import model.Passenger;
import model.Payment;
import org.junit.Test;
import service.PaymentService;
import service.TicketPdfService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Step 10 test suite verifying simulated payment success/failure,
 * duplicate payment prevention, unauthorized access blocking, and OpenPDF e-ticket generation.
 */
public class PaymentAndTicketModuleTest {

    private static class InMemoryPaymentEnv {
        final Map<Integer, BookingDetails> bookings = new HashMap<>();
        final Map<Integer, String> bookingSuccessPayment = new HashMap<>();
        int paySeq = 1;

        InMemoryPaymentEnv() {
            BookingDetails b = new BookingDetails();
            b.setBookingId(10);
            b.setUserId(2);
            b.setPnr("4829103847");
            b.setTrainNumber("12007");
            b.setTrainName("Mysuru Shatabdi Express");
            b.setTrainType("Shatabdi");
            b.setTravelClass("CC");
            b.setSourceCode("MAS");
            b.setSourceStation("MGR Chennai Central");
            b.setDestinationCode("SBC");
            b.setDestinationStation("KSR Bengaluru City Junction");
            b.setJourneyDate("2026-12-15");
            b.setDepartureTime("06:00");
            b.setArrivalTime("10:45");
            b.setTotalFare(new BigDecimal("1200.00"));
            b.setBookingStatus("PENDING");
            b.setPaymentStatus("PENDING");

            Passenger p = new Passenger();
            p.setPassengerName("Rahul Sharma");
            p.setAge(28);
            p.setGender("MALE");
            p.setCoachNumber("C1");
            p.setCoachType("CC");
            p.setSeatNumber(4);
            p.setSeatType("WINDOW");
            b.setPassengers(List.of(p));

            bookings.put(10, b);
        }

        BookingDAO bookingDAO() {
            return new BookingDAO() {
                @Override
                public BookingDetails getBookingDetailsById(int bookingId) {
                    return bookings.get(bookingId);
                }
            };
        }

        PaymentDAO paymentDAO() {
            return new PaymentDAO() {
                @Override
                public Payment processPaymentTransaction(
                        int bookingId, int requestingUserId, boolean isAdmin,
                        String paymentMethod, String simulatedOutcome) {
                    BookingDetails b = bookings.get(bookingId);
                    if (b == null) throw new IllegalArgumentException("Booking not found.");
                    if (!isAdmin && b.getUserId() != requestingUserId) {
                        throw new SecurityException("You are not authorized to pay for this booking.");
                    }
                    if ("CANCELLED".equals(b.getBookingStatus())) {
                        throw new IllegalStateException("Cannot pay for a cancelled booking.");
                    }
                    if (bookingSuccessPayment.containsKey(bookingId)) {
                        throw new IllegalStateException("Payment has already been completed for this booking.");
                    }

                    String txnId = "TXN-SIM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
                    Payment p = new Payment();
                    p.setPaymentId(paySeq++);
                    p.setBookingId(bookingId);
                    p.setAmount(b.getTotalFare());
                    p.setPaymentMethod(paymentMethod);
                    p.setTransactionId(txnId);

                    if ("FAILED".equalsIgnoreCase(simulatedOutcome)) {
                        p.setPaymentStatus("FAILED");
                        b.setPaymentStatus("FAILED");
                    } else {
                        p.setPaymentStatus("SUCCESS");
                        b.setBookingStatus("CONFIRMED");
                        b.setPaymentStatus("SUCCESS");
                        b.setPaymentMethod(paymentMethod);
                        b.setTransactionId(txnId);
                        bookingSuccessPayment.put(bookingId, txnId);
                    }
                    return p;
                }
            };
        }
    }

    @Test
    public void testSuccessfulSimulatedPaymentConfirmsBooking() throws SQLException {
        InMemoryPaymentEnv env = new InMemoryPaymentEnv();
        PaymentService svc = new PaymentService(env.paymentDAO(), env.bookingDAO());

        Map<String, Object> res = svc.processSimulatedPayment(10, 2, false, "UPI", "SUCCESS");
        Payment p = (Payment) res.get("payment");
        BookingDetails b = (BookingDetails) res.get("booking");

        assertEquals("SUCCESS", p.getPaymentStatus());
        assertEquals(new BigDecimal("1200.00"), p.getAmount());
        assertEquals("CONFIRMED", b.getBookingStatus());
        assertNotNull(p.getTransactionId());
    }

    @Test
    public void testFailedSimulatedPaymentKeepsBookingPending() throws SQLException {
        InMemoryPaymentEnv env = new InMemoryPaymentEnv();
        PaymentService svc = new PaymentService(env.paymentDAO(), env.bookingDAO());

        Map<String, Object> res = svc.processSimulatedPayment(10, 2, false, "CARD", "FAILED");
        Payment p = (Payment) res.get("payment");
        BookingDetails b = (BookingDetails) res.get("booking");

        assertEquals("FAILED", p.getPaymentStatus());
        assertEquals("PENDING", b.getBookingStatus());

        // Retry with SUCCESS should work after FAILED attempt
        Map<String, Object> retry = svc.processSimulatedPayment(10, 2, false, "UPI", "SUCCESS");
        assertEquals("CONFIRMED", ((BookingDetails) retry.get("booking")).getBookingStatus());
    }

    @Test(expected = IllegalStateException.class)
    public void testDuplicateSuccessfulPaymentBlocked() throws SQLException {
        InMemoryPaymentEnv env = new InMemoryPaymentEnv();
        PaymentService svc = new PaymentService(env.paymentDAO(), env.bookingDAO());

        svc.processSimulatedPayment(10, 2, false, "UPI", "SUCCESS");
        svc.processSimulatedPayment(10, 2, false, "CARD", "SUCCESS");
    }

    @Test(expected = SecurityException.class)
    public void testUnauthorizedPaymentRejected() throws SQLException {
        InMemoryPaymentEnv env = new InMemoryPaymentEnv();
        PaymentService svc = new PaymentService(env.paymentDAO(), env.bookingDAO());

        svc.processSimulatedPayment(10, 999, false, "UPI", "SUCCESS");
    }

    @Test
    public void testTicketPdfGenerationProducesValidPdfBytes() throws SQLException {
        InMemoryPaymentEnv env = new InMemoryPaymentEnv();
        PaymentService svc = new PaymentService(env.paymentDAO(), env.bookingDAO());
        Map<String, Object> res = svc.processSimulatedPayment(10, 2, false, "NET_BANKING", "SUCCESS");
        BookingDetails confirmed = (BookingDetails) res.get("booking");

        byte[] pdf = new TicketPdfService().generateTicketPdf(confirmed);
        assertNotNull(pdf);
        assertTrue("PDF output should be non-empty", pdf.length > 500);
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header);
    }
}
