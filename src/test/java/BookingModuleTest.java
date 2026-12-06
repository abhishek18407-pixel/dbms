import dao.AvailabilityDAO;
import dao.BookingDAO;
import model.BookingDetails;
import model.Passenger;
import model.TrainAvailability;
import org.junit.Test;
import service.BookingService;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Step 5 unit & transaction rollback test suite for ticket booking.
 */
public class BookingModuleTest {

    private static Passenger pax(String name, int age, String gender, String berth) {
        Passenger p = new Passenger();
        p.setPassengerName(name);
        p.setAge(age);
        p.setGender(gender);
        p.setBerthPreference(berth);
        return p;
    }

    private static class StubAvailabilityDAO extends AvailabilityDAO {
        private int available;

        StubAvailabilityDAO(int available) {
            this.available = available;
        }

        @Override
        public TrainAvailability getAvailabilityForScheduleAndClass(
                int scheduleId, String coachType, int srcStationId, int dstStationId) {
            return new TrainAvailability(
                    scheduleId, 1, coachType, 12, 12 - available, available,
                    new BigDecimal("1000.00"), available > 0 ? "AVAILABLE" : "WAITLIST");
        }
    }

    private static class StubBookingDAO extends BookingDAO {
        private final StubAvailabilityDAO avail;

        StubBookingDAO(StubAvailabilityDAO avail) {
            this.avail = avail;
        }

        @Override
        public BookingDetails createBookingTransaction(
                int userId, int scheduleId, int sourceStationId, int destStationId,
                String coachType, String paymentMethod, List<Passenger> passengers) {
            if (avail.available < passengers.size()) {
                throw new IllegalStateException("Insufficient seats available.");
            }
            avail.available -= passengers.size();

            BookingDetails bd = new BookingDetails();
            bd.setBookingId(101);
            bd.setUserId(userId);
            bd.setScheduleId(scheduleId);
            bd.setPnr("PNR9012345");
            bd.setBookingStatus("CONFIRMED");
            bd.setTotalFare(new BigDecimal("1000.00").multiply(BigDecimal.valueOf(passengers.size())));

            List<Passenger> allocated = new ArrayList<>();
            for (int i = 0; i < passengers.size(); i++) {
                Passenger p = passengers.get(i);
                p.setCoachNumber("B1");
                p.setCoachType(coachType);
                p.setSeatNumber(i + 1);
                p.setSeatType(p.getBerthPreference() != null ? p.getBerthPreference() : "LOWER");
                p.setReservationStatus("BOOKED");
                allocated.add(p);
            }
            bd.setPassengers(allocated);
            return bd;
        }
    }

    @Test
    public void testSinglePassengerBookingConfirmation() throws SQLException {
        StubAvailabilityDAO avail = new StubAvailabilityDAO(5);
        BookingService service = new BookingService(new StubBookingDAO(avail), avail);

        BookingDetails res = service.bookTickets(2, 1, 3, 1, "3A", null,
                List.of(pax("Rahul Sharma", 28, "MALE", "LOWER")));

        assertEquals("CONFIRMED", res.getBookingStatus());
        assertTrue(res.getPnr().startsWith("PNR"));
        assertEquals(new BigDecimal("1000.00"), res.getTotalFare());
        assertEquals(1, res.getPassengers().size());
        assertEquals(Integer.valueOf(1), res.getPassengers().get(0).getSeatNumber());
        assertEquals(4, avail.available);
    }

    @Test
    public void testMultiplePassengerBookingAndFareCalculation() throws SQLException {
        StubAvailabilityDAO avail = new StubAvailabilityDAO(5);
        BookingService service = new BookingService(new StubBookingDAO(avail), avail);

        BookingDetails res = service.bookTickets(2, 1, 3, 1, "3A", null, List.of(
                pax("Passenger One", 30, "MALE", "LOWER"),
                pax("Passenger Two", 27, "FEMALE", "UPPER"),
                pax("Passenger Three", 12, "OTHER", "NO_PREF")
        ));

        assertEquals(3, res.getPassengers().size());
        assertEquals(new BigDecimal("3000.00"), res.getTotalFare());
        assertEquals(2, avail.available);
    }

    @Test(expected = IllegalStateException.class)
    public void testInsufficientSeatAvailabilityRejected() throws SQLException {
        StubAvailabilityDAO avail = new StubAvailabilityDAO(1);
        BookingService service = new BookingService(new StubBookingDAO(avail), avail);

        service.bookTickets(2, 1, 3, 1, "3A", null, List.of(
                pax("Passenger One", 30, "MALE", "NO_PREF"),
                pax("Passenger Two", 25, "FEMALE", "NO_PREF")
        ));
    }

    @Test(expected = IllegalStateException.class)
    public void testOverbookingPreventionAcrossSequentialRequests() throws SQLException {
        StubAvailabilityDAO avail = new StubAvailabilityDAO(1);
        BookingService service = new BookingService(new StubBookingDAO(avail), avail);

        service.bookTickets(2, 1, 3, 1, "3A", null, List.of(pax("First User", 29, "MALE", "LOWER")));
        service.bookTickets(3, 1, 3, 1, "3A", null, List.of(pax("Second User", 26, "FEMALE", "LOWER")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidPassengerInfoRejected() throws SQLException {
        StubAvailabilityDAO avail = new StubAvailabilityDAO(5);
        BookingService service = new BookingService(new StubBookingDAO(avail), avail);

        service.bookTickets(2, 1, 3, 1, "3A", null, List.of(pax("A", 150, "MALE", "LOWER")));
    }

    @Test(expected = SecurityException.class)
    public void testUnauthenticatedBookingRejected() throws SQLException {
        StubAvailabilityDAO avail = new StubAvailabilityDAO(5);
        BookingService service = new BookingService(new StubBookingDAO(avail), avail);

        service.bookTickets(0, 1, 3, 1, "3A", null, List.of(pax("Rahul Sharma", 28, "MALE", "LOWER")));
    }

    @Test
    public void testTransactionRollbackOnDatabaseFailure() {
        AtomicBoolean committed = new AtomicBoolean(false);
        AtomicBoolean rolledBack = new AtomicBoolean(false);
        AtomicInteger psCounter = new AtomicInteger(0);

        BookingDAO rollbackTestingDao = new BookingDAO() {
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
                                    int callIdx = psCounter.incrementAndGet();
                                    return createMockStatement(callIdx);
                                default:
                                    return null;
                            }
                        });
            }
        };

        try {
            rollbackTestingDao.createBookingTransaction(
                    2, 1, 3, 1, "3A", null, List.of(pax("Test Rollback", 24, "MALE", "NO_PREF")));
            fail("Expected SQLException when seat_reservations insert fails");
        } catch (SQLException expected) {
            assertTrue("Expected transaction rollback on SQL failure", rolledBack.get());
            assertFalse("Commit must NOT be called when transaction fails", committed.get());
        }
    }

    private PreparedStatement createMockStatement(int callIdx) {
        return (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class[]{PreparedStatement.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("executeQuery".equals(name)) {
                        return createMockResultSet(callIdx);
                    }
                    if ("executeUpdate".equals(name)) {
                        if (callIdx >= 7) {
                            throw new SQLException("Simulated constraint failure during reservation insert", "23000", 1062);
                        }
                        return 1;
                    }
                    if ("getGeneratedKeys".equals(name)) {
                        return createKeysResultSet();
                    }
                    if ("close".equals(name)) return null;
                    return null;
                });
    }

    private ResultSet createMockResultSet(int callIdx) {
        AtomicBoolean read = new AtomicBoolean(false);
        return (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class[]{ResultSet.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("next".equals(name)) {
                        return read.compareAndSet(false, true);
                    }
                    if ("getInt".equals(name)) {
                        String col = String.valueOf(args[0]);
                        if ("train_id".equals(col)) return 1;
                        if ("active".equals(col)) return 1;
                        if ("src_stop".equals(col)) return 1;
                        if ("dst_stop".equals(col)) return 3;
                        if ("seat_id".equals(col)) return 10;
                        return 0;
                    }
                    if ("getString".equals(name)) {
                        String col = String.valueOf(args[0]);
                        if ("train_type".equals(col)) return "Express";
                        if ("schedule_status".equals(col)) return "ON_TIME";
                        if ("seat_type".equals(col)) return "LOWER";
                        return "";
                    }
                    if ("getDate".equals(name)) {
                        return Date.valueOf(LocalDate.now().plusDays(1));
                    }
                    if ("close".equals(name)) return null;
                    return null;
                });
    }

    private ResultSet createKeysResultSet() {
        AtomicBoolean read = new AtomicBoolean(false);
        return (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class[]{ResultSet.class},
                (proxy, method, args) -> {
                    if ("next".equals(method.getName())) return read.compareAndSet(false, true);
                    if ("getInt".equals(method.getName())) return 555;
                    return null;
                });
    }
}
