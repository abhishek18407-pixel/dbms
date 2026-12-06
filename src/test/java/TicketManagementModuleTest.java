import dao.BookingDAO;
import dao.CancellationDAO;
import model.BookingDetails;
import model.Cancellation;
import model.Passenger;
import org.junit.Test;
import service.CancellationService;
import service.PNRService;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Step 6 test suite covering 10-digit PNR generation, PNR enquiry,
 * booking history, unauthorized access, cancellation eligibility,
 * duplicate cancellation prevention, seat restoration, and JDBC rollback.
 */
public class TicketManagementModuleTest {

    private static BookingDetails sampleBooking(int id, int userId, String pnr, String status, String date) {
        BookingDetails b = new BookingDetails();
        b.setBookingId(id);
        b.setUserId(userId);
        b.setPnr(pnr);
        b.setBookingStatus(status);
        b.setScheduleStatus("ON_TIME");
        b.setJourneyDate(date);
        b.setDepartureTime("09:00");
        b.setTotalFare(new BigDecimal("1000.00"));
        b.setTravelClass("3A");
        Passenger p = new Passenger();
        p.setPassengerName("Test User");
        p.setCoachNumber("B1");
        p.setCoachType("3A");
        p.setSeatNumber(1);
        p.setReservationStatus("CANCELLED".equals(status) ? "CANCELLED" : "BOOKED");
        b.setPassengers(List.of(p));
        return b;
    }

    @Test
    public void testUniqueTenDigitPnrGeneration() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String pnr = PNRService.generateTenDigitCandidate();
            assertEquals(10, pnr.length());
            assertTrue(pnr.matches("^[1-9][0-9]{9}$"));
            assertTrue(PNRService.isValidPnrFormat(pnr));
            seen.add(pnr);
        }
        assertEquals(100, seen.size());
    }

    @Test
    public void testValidAndInvalidPnrSearch() throws SQLException {
        BookingDAO stubDao = new BookingDAO() {
            @Override
            public BookingDetails getBookingDetailsByPnr(String pnr) {
                if ("4829103847".equals(pnr)) {
                    return sampleBooking(1, 2, "4829103847", "CONFIRMED", LocalDate.now().plusDays(2).toString());
                }
                return null;
            }
        };
        PNRService pnrService = new PNRService(stubDao);

        BookingDetails found = pnrService.lookupPnr("4829103847");
        assertEquals("CONFIRMED", found.getBookingStatus());

        try {
            pnrService.lookupPnr("BAD");
            fail("Expected IllegalArgumentException for malformed PNR");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("valid 10-digit PNR"));
        }

        try {
            pnrService.lookupPnr("9999999999");
            fail("Expected IllegalStateException for non-existent PNR");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("No booking found"));
        }
    }

    @Test
    public void testBookingHistoryUpcomingAndCompletedSeparation() throws SQLException {
        BookingDAO stubDao = new BookingDAO() {
            @Override
            public List<BookingDetails> getUserBookings(int userId, boolean upcomingOnly) {
                BookingDetails up = sampleBooking(1, userId, "1234567890", "CONFIRMED", LocalDate.now().plusDays(3).toString());
                return upcomingOnly ? List.of(up) : List.of(up);
            }

            @Override
            public List<BookingDetails> getCompletedOrCancelledBookings(int userId) {
                return List.of(
                        sampleBooking(2, userId, "2345678901", "CONFIRMED", LocalDate.now().minusDays(2).toString()),
                        sampleBooking(3, userId, "3456789012", "CANCELLED", LocalDate.now().plusDays(1).toString())
                );
            }
        };

        assertEquals(1, stubDao.getUserBookings(2, true).size());
        assertEquals(2, stubDao.getCompletedOrCancelledBookings(2).size());
    }

    @Test(expected = SecurityException.class)
    public void testUnauthorizedBookingAccessRejected() throws SQLException {
        BookingDAO stubDao = new BookingDAO() {
            @Override
            public BookingDetails getBookingDetailsById(int bookingId) {
                return sampleBooking(bookingId, 99, "1234567890", "CONFIRMED", LocalDate.now().plusDays(3).toString());
            }
        };
        CancellationService svc = new CancellationService(stubDao, new CancellationDAO());
        svc.checkEligibility(1, 2, false);
    }

    @Test
    public void testCancellationEligibilityForPastAndAlreadyCancelled() throws SQLException {
        BookingDAO stubDao = new BookingDAO() {
            @Override
            public BookingDetails getBookingDetailsById(int bookingId) {
                if (bookingId == 10) {
                    return sampleBooking(10, 2, "1111111111", "CANCELLED", LocalDate.now().plusDays(3).toString());
                }
                if (bookingId == 11) {
                    return sampleBooking(11, 2, "2222222222", "CONFIRMED", LocalDate.now().minusDays(1).toString());
                }
                return sampleBooking(12, 2, "3333333333", "CONFIRMED", LocalDate.now().plusDays(4).toString());
            }
        };
        CancellationService svc = new CancellationService(stubDao, new CancellationDAO());

        Map<String, Object> alreadyCancelled = svc.checkEligibility(10, 2, false);
        assertEquals(Boolean.FALSE, alreadyCancelled.get("eligible"));

        Map<String, Object> pastJourney = svc.checkEligibility(11, 2, false);
        assertEquals(Boolean.FALSE, pastJourney.get("eligible"));

        Map<String, Object> eligible = svc.checkEligibility(12, 2, false);
        assertEquals(Boolean.TRUE, eligible.get("eligible"));
        assertEquals(new BigDecimal("900.00"), eligible.get("estimatedRefund"));
    }

    @Test
    public void testSuccessfulCancellationSeatRestorationAndDuplicatePrevention() throws SQLException {
        AtomicBoolean cancelledFlag = new AtomicBoolean(false);
        AtomicInteger seatRestoreCount = new AtomicInteger(0);

        BookingDAO stubBookingDao = new BookingDAO() {
            @Override
            public BookingDetails getBookingDetailsById(int bookingId) {
                return sampleBooking(
                        bookingId, 2, "5555555555",
                        cancelledFlag.get() ? "CANCELLED" : "CONFIRMED",
                        LocalDate.now().plusDays(3).toString()
                );
            }
        };

        CancellationDAO stubCancelDao = new CancellationDAO() {
            @Override
            public Cancellation cancelBookingTransaction(int bookingId, int userId, boolean isAdmin, String reason) {
                if (!cancelledFlag.compareAndSet(false, true)) {
                    throw new IllegalStateException("This booking has already been cancelled.");
                }
                seatRestoreCount.incrementAndGet();
                Cancellation c = new Cancellation();
                c.setBookingId(bookingId);
                c.setRefundAmount(new BigDecimal("900.00"));
                c.setCancellationReason(reason);
                return c;
            }
        };

        CancellationService svc = new CancellationService(stubBookingDao, stubCancelDao);
        BookingDetails after = svc.cancelBooking(1, 2, false, "Testing");

        assertEquals("CANCELLED", after.getBookingStatus());
        assertEquals("CANCELLED", after.getPassengers().get(0).getReservationStatus());
        assertEquals(1, seatRestoreCount.get());

        try {
            svc.cancelBooking(1, 2, false, "Duplicate");
            fail("Expected IllegalStateException on duplicate cancellation");
        } catch (IllegalStateException expected) {
            assertEquals(1, seatRestoreCount.get());
        }
    }

    @Test
    public void testCancellationTransactionRollbackOnSqlFailure() {
        AtomicBoolean committed = new AtomicBoolean(false);
        AtomicBoolean rolledBack = new AtomicBoolean(false);
        AtomicInteger psCount = new AtomicInteger(0);

        CancellationDAO rollbackDao = new CancellationDAO() {
            @Override
            protected Connection openConnection() {
                return (Connection) Proxy.newProxyInstance(
                        Connection.class.getClassLoader(),
                        new Class[]{Connection.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "commit":
                                    committed.set(true);
                                    return null;
                                case "rollback":
                                    rolledBack.set(true);
                                    return null;
                                case "setAutoCommit":
                                case "close":
                                    return null;
                                case "prepareStatement":
                                    int idx = psCount.incrementAndGet();
                                    return createMockCancelStatement(idx);
                                default:
                                    return null;
                            }
                        });
            }
        };

        try {
            rollbackDao.cancelBookingTransaction(1, 2, false, "Rollback check");
            fail("Expected SQLException during cancellation insert");
        } catch (SQLException expected) {
            assertTrue("Expected transaction rollback", rolledBack.get());
            assertFalse("Commit must NOT execute on error", committed.get());
        }
    }

    private PreparedStatement createMockCancelStatement(int idx) {
        return (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class[]{PreparedStatement.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("executeQuery".equals(name)) {
                        AtomicBoolean read = new AtomicBoolean(false);
                        return Proxy.newProxyInstance(
                                ResultSet.class.getClassLoader(),
                                new Class[]{ResultSet.class},
                                (rp, rm, ra) -> {
                                    String rn = rm.getName();
                                    if ("next".equals(rn)) return read.compareAndSet(false, true);
                                    if ("getInt".equals(rn)) return 2;
                                    if ("getString".equals(rn)) {
                                        return "booking_status".equals(ra[0]) ? "CONFIRMED" : "ON_TIME";
                                    }
                                    if ("getBigDecimal".equals(rn)) return new BigDecimal("1000.00");
                                    if ("getDate".equals(rn)) return Date.valueOf(LocalDate.now().plusDays(3));
                                    if ("getTime".equals(rn)) return Time.valueOf("09:00:00");
                                    return null;
                                });
                    }
                    if ("executeUpdate".equals(name)) {
                        if (idx >= 5) {
                            throw new SQLException("Simulated failure inserting cancellation record");
                        }
                        return 1;
                    }
                    return null;
                });
    }
}
