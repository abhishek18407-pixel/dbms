package service;

import dao.AvailabilityDAO;
import dao.StationDAO;
import dao.TrainDAO;
import model.Station;
import model.TrainAvailability;
import model.TrainSearchResult;
import util.ValidationUtil;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Business logic and input validation for train search and seat availability lookup.
 */
public class TrainService {

    private final TrainDAO trainDAO;
    private final StationDAO stationDAO;
    private final AvailabilityDAO availabilityDAO;

    public TrainService() {
        this(new TrainDAO(), new StationDAO(), new AvailabilityDAO());
    }

    public TrainService(TrainDAO trainDAO, StationDAO stationDAO, AvailabilityDAO availabilityDAO) {
        this.trainDAO = trainDAO;
        this.stationDAO = stationDAO;
        this.availabilityDAO = availabilityDAO;
    }

    /**
     * Searches trains using station IDs OR station codes/names and validates journey date.
     */
    public List<TrainSearchResult> searchTrains(String sourceInput, String destInput, String journeyDate)
            throws SQLException {
        if (ValidationUtil.isBlank(sourceInput) || ValidationUtil.isBlank(destInput)) {
            throw new IllegalArgumentException("Both source station and destination station are required.");
        }
        LocalDate parsedDate = parseAndValidateDate(journeyDate);

        Station source = resolveStation(sourceInput, "source");
        Station dest = resolveStation(destInput, "destination");

        if (source.getStationId() == dest.getStationId()) {
            throw new IllegalArgumentException("Source and destination stations cannot be the same.");
        }

        return trainDAO.searchTrains(source.getStationId(), dest.getStationId(), parsedDate.toString());
    }

    public TrainAvailability checkClassAvailability(
            int scheduleId, String coachType, int sourceStationId, int destStationId) throws SQLException {
        if (scheduleId <= 0 || sourceStationId <= 0 || destStationId <= 0) {
            throw new IllegalArgumentException("Valid schedule and station IDs are required.");
        }
        if (sourceStationId == destStationId) {
            throw new IllegalArgumentException("Source and destination stations cannot be the same.");
        }
        if (!ValidationUtil.isValidCoachType(coachType)) {
            throw new IllegalArgumentException("Invalid travel class selected.");
        }
        TrainAvailability availability = availabilityDAO.getAvailabilityForScheduleAndClass(
                scheduleId, coachType, sourceStationId, destStationId);
        if (availability == null) {
            throw new IllegalArgumentException("Availability not found for the selected schedule, route, and class.");
        }
        return availability;
    }

    private Station resolveStation(String input, String label) throws SQLException {
        String trimmed = input.trim();
        Station station = null;
        if (trimmed.chars().allMatch(Character::isDigit)) {
            station = stationDAO.getStationById(Integer.parseInt(trimmed));
        }
        if (station == null) {
            station = stationDAO.findByCodeOrName(trimmed);
        }
        if (station == null) {
            throw new IllegalArgumentException("Invalid " + label + " station: '" + trimmed + "'.");
        }
        return station;
    }

    private LocalDate parseAndValidateDate(String journeyDate) {
        if (ValidationUtil.isBlank(journeyDate)) {
            throw new IllegalArgumentException("Journey date is required.");
        }
        try {
            LocalDate date = LocalDate.parse(journeyDate.trim());
            if (date.isBefore(LocalDate.now())) {
                throw new IllegalArgumentException("Journey date cannot be in the past.");
            }
            return date;
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid journey date format. Expected YYYY-MM-DD.");
        }
    }
}
