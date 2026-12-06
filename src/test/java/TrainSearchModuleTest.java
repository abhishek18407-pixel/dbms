import dao.AvailabilityDAO;
import dao.StationDAO;
import dao.TrainDAO;
import model.Station;
import model.TrainAvailability;
import model.TrainSearchResult;
import org.junit.Before;
import org.junit.Test;
import service.TrainService;
import util.FareCalculator;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Step 4 test suite verifying train search validation, availability status mapping,
 * multi-train/no-train results, and fare calculation.
 */
public class TrainSearchModuleTest {

    private TrainService trainService;
    private String tomorrow;

    private static class StubStationDAO extends StationDAO {
        private final Map<Integer, Station> byId = Map.of(
                1, new Station(1, "SBC", "KSR Bengaluru City Junction", "Bengaluru"),
                3, new Station(3, "MAS", "MGR Chennai Central", "Chennai"),
                10, new Station(10, "NDLS", "New Delhi", "Delhi")
        );

        @Override
        public Station getStationById(int stationId) {
            return byId.get(stationId);
        }

        @Override
        public Station findByCodeOrName(String query) {
            String q = query.trim();
            return byId.values().stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(q)
                            || s.getStationName().equalsIgnoreCase(q)
                            || s.getCity().equalsIgnoreCase(q))
                    .findFirst()
                    .orElse(null);
        }
    }

    private static class StubTrainDAO extends TrainDAO {
        @Override
        public List<TrainSearchResult> searchTrains(int srcId, int dstId, String journeyDate) {
            if (srcId == 3 && dstId == 1) {
                TrainSearchResult t1 = new TrainSearchResult();
                t1.setScheduleId(1);
                t1.setTrainId(1);
                t1.setTrainNumber("12007");
                t1.setTrainName("Mysuru Shatabdi Express");
                t1.setClasses(List.of(
                        new TrainSearchResult.ClassAvailability("CC", 10, 12, new BigDecimal("1092.00"), "AVAILABLE"),
                        new TrainSearchResult.ClassAvailability("EC", 2, 8, new BigDecimal("2184.00"), "LIMITED")
                ));

                TrainSearchResult t2 = new TrainSearchResult();
                t2.setScheduleId(5);
                t2.setTrainId(3);
                t2.setTrainNumber("20607");
                t2.setTrainName("MGR Chennai - Mysuru Vande Bharat");
                t2.setClasses(List.of(
                        new TrainSearchResult.ClassAvailability("CC", 0, 12, new BigDecimal("1218.00"), "WAITLIST"),
                        new TrainSearchResult.ClassAvailability("EC", 8, 8, new BigDecimal("2436.00"), "AVAILABLE")
                ));
                return List.of(t1, t2);
            }
            return Collections.emptyList();
        }
    }

    private static class StubAvailabilityDAO extends AvailabilityDAO {
        @Override
        public TrainAvailability getAvailabilityForScheduleAndClass(
                int scheduleId, String coachType, int srcStationId, int dstStationId) {
            if (scheduleId == 1 && "CC".equalsIgnoreCase(coachType)) {
                return new TrainAvailability(1, 1, "CC", 12, 2, 10, new BigDecimal("1092.00"), "AVAILABLE");
            }
            return null;
        }
    }

    @Before
    public void setUp() {
        trainService = new TrainService(new StubTrainDAO(), new StubStationDAO(), new StubAvailabilityDAO());
        tomorrow = LocalDate.now().plusDays(1).toString();
    }

    @Test
    public void testValidSourceAndDestinationMultipleTrains() throws SQLException {
        List<TrainSearchResult> results = trainService.searchTrains("MAS", "Bengaluru", tomorrow);
        assertEquals(2, results.size());
        assertEquals("12007", results.get(0).getTrainNumber());
        assertEquals("20607", results.get(1).getTrainNumber());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidStationNameRejected() throws SQLException {
        trainService.searchTrains("UNKNOWN_CITY", "SBC", tomorrow);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testSameSourceAndDestinationRejected() throws SQLException {
        trainService.searchTrains("MAS", "3", tomorrow);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testPastJourneyDateRejected() throws SQLException {
        trainService.searchTrains("MAS", "SBC", LocalDate.now().minusDays(1).toString());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidDateFormatRejected() throws SQLException {
        trainService.searchTrains("MAS", "SBC", "07-12-2026");
    }

    @Test
    public void testNoTrainsAvailableReturnsEmptyList() throws SQLException {
        List<TrainSearchResult> results = trainService.searchTrains("MAS", "NDLS", tomorrow);
        assertTrue(results.isEmpty());
    }

    @Test
    public void testDifferentClassAvailabilityAndBookingStatus() throws SQLException {
        List<TrainSearchResult> results = trainService.searchTrains("MAS", "SBC", tomorrow);
        List<TrainSearchResult.ClassAvailability> vandeClasses = results.get(1).getClasses();
        assertEquals("WAITLIST", vandeClasses.get(0).getBookingStatus());
        assertEquals("AVAILABLE", vandeClasses.get(1).getBookingStatus());

        TrainAvailability single = trainService.checkClassAvailability(1, "CC", 3, 1);
        assertEquals(10, single.getAvailableSeats());
        assertEquals("AVAILABLE", single.getBookingStatus());
        assertEquals("LIMITED", AvailabilityDAO.resolveBookingStatus(2, "ON_TIME"));
        assertEquals("CANCELLED", AvailabilityDAO.resolveBookingStatus(5, "CANCELLED"));
    }

    @Test
    public void testFareCalculationByClassAndDistance() {
        BigDecimal ccShort = FareCalculator.calculateFarePerPassenger("CC", "Shatabdi", 1, 3);
        BigDecimal ecShort = FareCalculator.calculateFarePerPassenger("EC", "Shatabdi", 1, 3);
        BigDecimal ccLong = FareCalculator.calculateFarePerPassenger("CC", "Shatabdi", 1, 4);

        assertTrue(ecShort.compareTo(ccShort) > 0);
        assertTrue(ccLong.compareTo(ccShort) > 0);
    }
}
