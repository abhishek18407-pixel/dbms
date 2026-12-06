import dao.AvailabilityDAO;
import dao.BookingDAO;
import dao.TrainDAO;
import model.Schedule;
import model.TrainAvailability;
import model.TrainSearchResult;
import org.junit.Test;
import service.BookingService;
import util.FareCalculator;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Step 9 tests for itemized fare calculation (base + reservation + convenience + GST),
 * server-side fare preview, and invalid passenger/count handling.
 */
public class Step9BookingWorkflowTest {

    @Test
    public void testFareBreakdownWithApplicableChargesForACAndSleeper() {
        FareCalculator.FareBreakdown sl = FareCalculator.calculateBookingFareBreakdown("SL", "Express", 1, 3, 2);
        // SL: 2 stops * 220 * 1.0 = 440/pax -> 880 base + 40 res + 25 conv + 0 GST = 945.00
        assertEquals(new BigDecimal("440.00"), sl.getBaseFarePerPassenger());
        assertEquals(new BigDecimal("880.00"), sl.getBaseFareTotal());
        assertEquals(new BigDecimal("40.00"), sl.getReservationChargesTotal());
        assertEquals(new BigDecimal("25.00"), sl.getConvenienceFee());
        assertEquals(new BigDecimal("0.00"), sl.getGstAmount());
        assertEquals(new BigDecimal("945.00"), sl.getTotalFare());

        FareCalculator.FareBreakdown ac3 = FareCalculator.calculateBookingFareBreakdown("3A", "Express", 1, 3, 1);
        // 3A: 2 * 560 = 1120 base + 40 res = 1160; 5% GST = 58.00; + 25 conv = 1243.00
        assertEquals(new BigDecimal("1120.00"), ac3.getBaseFareTotal());
        assertEquals(new BigDecimal("40.00"), ac3.getReservationChargesTotal());
        assertEquals(new BigDecimal("25.00"), ac3.getConvenienceFee());
        assertEquals(new BigDecimal("58.00"), ac3.getGstAmount());
        assertEquals(new BigDecimal("1243.00"), ac3.getTotalFare());
    }

    @Test
    public void testServerSideFarePreview() throws SQLException {
        AvailabilityDAO stubAvail = new AvailabilityDAO() {
            @Override
            public TrainAvailability getAvailabilityForScheduleAndClass(
                    int scheduleId, String coachType, int srcStationId, int dstStationId) {
                return new TrainAvailability(scheduleId, 1, coachType, 12, 2, 10, new BigDecimal("560.00"), "AVAILABLE");
            }
        };

        TrainDAO stubTrain = new TrainDAO() {
            @Override
            public Schedule getScheduleById(int scheduleId) {
                Schedule s = new Schedule();
                s.setScheduleId(scheduleId);
                s.setTrainId(1);
                s.setJourneyDate(LocalDate.now().plusDays(1).toString());
                return s;
            }

            @Override
            public List<TrainSearchResult> searchTrains(int sourceStationId, int destStationId, String journeyDate) {
                TrainSearchResult r = new TrainSearchResult();
                r.setScheduleId(1);
                r.setTrainId(1);
                r.setTrainType("Express");
                r.setSrcStop(1);
                r.setDstStop(3);
                return List.of(r);
            }
        };

        BookingService service = new BookingService(new BookingDAO(), stubAvail, stubTrain);
        Map<String, Object> preview = service.previewFare(1, 3, 1, "3A", 2);

        TrainAvailability av = (TrainAvailability) preview.get("availability");
        FareCalculator.FareBreakdown bd = (FareCalculator.FareBreakdown) preview.get("breakdown");

        assertEquals(10, av.getAvailableSeats());
        assertEquals(2, bd.getPassengerCount());
        assertTrue(bd.getTotalFare().compareTo(bd.getBaseFareTotal()) > 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testPreviewFareRejectsExcessPassengers() throws SQLException {
        BookingService service = new BookingService(new BookingDAO(), new AvailabilityDAO(), new TrainDAO());
        service.previewFare(1, 3, 1, "3A", 7);
    }
}
