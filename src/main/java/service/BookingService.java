package service;

import dao.AvailabilityDAO;
import dao.BookingDAO;
import dao.TrainDAO;
import model.BookingDetails;
import model.Passenger;
import model.TrainAvailability;
import model.TrainRoute;
import model.TrainSearchResult;
import util.FareCalculator;
import util.ValidationUtil;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Business logic and validation layer for ticket booking, seat verification, and cancellation.
 */
public class BookingService {

    private static final int MAX_PASSENGERS_PER_BOOKING = 6;
    private static final Set<String> VALID_BERTH_PREFS = Set.of(
            "NO_PREF", "LOWER", "MIDDLE", "UPPER", "SIDE_LOWER", "SIDE_UPPER", "WINDOW", "AISLE", "MIDDLE_CHAIR"
    );

    private final BookingDAO bookingDAO;
    private final AvailabilityDAO availabilityDAO;
    private final TrainDAO trainDAO;

    public BookingService() {
        this(new BookingDAO(), new AvailabilityDAO(), new TrainDAO());
    }

    public BookingService(BookingDAO bookingDAO, AvailabilityDAO availabilityDAO) {
        this(bookingDAO, availabilityDAO, new TrainDAO());
    }

    public BookingService(BookingDAO bookingDAO, AvailabilityDAO availabilityDAO, TrainDAO trainDAO) {
        this.bookingDAO = bookingDAO;
        this.availabilityDAO = availabilityDAO;
        this.trainDAO = trainDAO;
    }

    public Map<String, Object> previewFare(
            int scheduleId, int sourceStationId, int destStationId, String coachType, int passengerCount)
            throws SQLException {
        if (scheduleId <= 0 || sourceStationId <= 0 || destStationId <= 0 || sourceStationId == destStationId) {
            throw new IllegalArgumentException("Valid schedule, source station, and destination station are required.");
        }
        if (!ValidationUtil.isValidCoachType(coachType)) {
            throw new IllegalArgumentException("Invalid travel class selected.");
        }
        if (passengerCount < 1 || passengerCount > MAX_PASSENGERS_PER_BOOKING) {
            throw new IllegalArgumentException("Passenger count must be between 1 and " + MAX_PASSENGERS_PER_BOOKING + ".");
        }

        TrainAvailability avail = availabilityDAO.getAvailabilityForScheduleAndClass(
                scheduleId, coachType, sourceStationId, destStationId);
        if (avail == null) {
            throw new IllegalArgumentException("Route, schedule, or coach class not found.");
        }

        model.Schedule sched = trainDAO.getScheduleById(scheduleId);
        List<TrainSearchResult> search = sched != null
                ? trainDAO.searchTrains(sourceStationId, destStationId, sched.getJourneyDate())
                : List.of();
        TrainSearchResult matched = search.stream()
                .filter(r -> r.getScheduleId() == scheduleId)
                .findFirst()
                .orElse(null);

        int srcStop = 1;
        int dstStop = 2;
        String trainType = "Express";
        if (matched != null) {
            srcStop = matched.getSrcStop();
            dstStop = matched.getDstStop();
            trainType = matched.getTrainType();
        } else {
            List<TrainRoute> routes = trainDAO.getRoutesByTrainId(avail.getTrainId());
            for (TrainRoute r : routes) {
                if (r.getStationId() == sourceStationId) srcStop = r.getStopNumber();
                if (r.getStationId() == destStationId) dstStop = r.getStopNumber();
            }
        }

        FareCalculator.FareBreakdown breakdown = FareCalculator.calculateBookingFareBreakdown(
                coachType, trainType, srcStop, dstStop, passengerCount);

        Map<String, Object> res = new HashMap<>();
        res.put("availability", avail);
        res.put("breakdown", breakdown);
        return res;
    }

    public BookingDetails bookTickets(
            int userId,
            int scheduleId,
            int sourceStationId,
            int destStationId,
            String coachType,
            String paymentMethod,
            List<Passenger> passengers) throws SQLException {

        if (userId <= 0) {
            throw new SecurityException("User must be logged in to book tickets.");
        }
        if (scheduleId <= 0 || sourceStationId <= 0 || destStationId <= 0) {
            throw new IllegalArgumentException("Valid train schedule, source station, and destination station are required.");
        }
        if (sourceStationId == destStationId) {
            throw new IllegalArgumentException("Source and destination stations cannot be the same.");
        }
        if (!ValidationUtil.isValidCoachType(coachType)) {
            throw new IllegalArgumentException("Invalid travel class selected.");
        }
        if (!ValidationUtil.isBlank(paymentMethod) && !ValidationUtil.isValidPaymentMethod(paymentMethod)) {
            throw new IllegalArgumentException("Invalid payment method.");
        }
        validatePassengers(passengers);

        // Re-check live availability from MySQL before starting booking transaction
        TrainAvailability latest = availabilityDAO.getAvailabilityForScheduleAndClass(
                scheduleId, coachType, sourceStationId, destStationId);
        if (latest == null) {
            throw new IllegalArgumentException("Selected train schedule, route, or travel class is invalid.");
        }
        if ("CANCELLED".equalsIgnoreCase(latest.getBookingStatus())) {
            throw new IllegalStateException("Selected train schedule is cancelled.");
        }
        if (latest.getAvailableSeats() < passengers.size()) {
            throw new IllegalStateException("Insufficient seats in " + coachType.toUpperCase()
                    + " (Requested: " + passengers.size() + ", Available: " + latest.getAvailableSeats() + ").");
        }

        return bookingDAO.createBookingTransaction(
                userId, scheduleId, sourceStationId, destStationId,
                coachType.trim().toUpperCase(),
                ValidationUtil.isBlank(paymentMethod) ? null : paymentMethod.trim().toUpperCase(),
                passengers
        );
    }

    public BookingDetails getByPnr(String pnr) throws SQLException {
        if (ValidationUtil.isBlank(pnr)) {
            throw new IllegalArgumentException("Please enter a valid PNR number.");
        }
        return bookingDAO.getBookingDetailsByPnr(pnr);
    }

    public BookingDetails getById(int bookingId) throws SQLException {
        return bookingDAO.getBookingDetailsById(bookingId);
    }

    public List<BookingDetails> getUserBookings(int userId, boolean upcomingOnly) throws SQLException {
        return bookingDAO.getUserBookings(userId, upcomingOnly);
    }

    public BookingDetails cancelBooking(int bookingId, int userId, boolean isAdmin, String reason) throws SQLException {
        return bookingDAO.cancelBookingTransaction(bookingId, userId, isAdmin, reason);
    }

    private void validatePassengers(List<Passenger> passengers) {
        if (passengers == null || passengers.isEmpty() || passengers.size() > MAX_PASSENGERS_PER_BOOKING) {
            throw new IllegalArgumentException("Please enter between 1 and " + MAX_PASSENGERS_PER_BOOKING + " passengers.");
        }
        for (Passenger p : passengers) {
            if (p == null || ValidationUtil.isBlank(p.getPassengerName()) || p.getPassengerName().trim().length() < 2) {
                throw new IllegalArgumentException("Every passenger must have a valid full name (at least 2 characters).");
            }
            if (p.getAge() < 1 || p.getAge() > 120) {
                throw new IllegalArgumentException("Passenger age must be between 1 and 120.");
            }
            if (!ValidationUtil.isValidGender(p.getGender())) {
                throw new IllegalArgumentException("Passenger gender must be MALE, FEMALE, or OTHER.");
            }
            if (!ValidationUtil.isBlank(p.getBerthPreference())
                    && !VALID_BERTH_PREFS.contains(p.getBerthPreference().trim().toUpperCase())) {
                throw new IllegalArgumentException("Invalid berth preference: " + p.getBerthPreference());
            }
        }
    }
}
