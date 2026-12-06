package model;

import java.math.BigDecimal;
import java.util.List;

/**
 * DTO representing a train search result for a source-destination pair on a date.
 */
public class TrainSearchResult {
    private int scheduleId;
    private int trainId;
    private String trainNumber;
    private String trainName;
    private String trainType;
    private String journeyDate;
    private String scheduleStatus;
    private int sourceStationId;
    private String sourceCode;
    private String sourceName;
    private int destinationStationId;
    private String destinationCode;
    private String destinationName;
    private int srcStop;
    private int dstStop;
    private String departureTime;
    private String arrivalTime;
    private int durationMinutes;
    private String durationFormatted;
    private List<ClassAvailability> classes;

    public static class ClassAvailability {
        private String coachType;
        private int availableSeats;
        private int totalSeats;
        private BigDecimal fare;
        private String bookingStatus;

        public ClassAvailability(String coachType, int availableSeats, int totalSeats, BigDecimal fare, String bookingStatus) {
            this.coachType = coachType;
            this.availableSeats = availableSeats;
            this.totalSeats = totalSeats;
            this.fare = fare;
            this.bookingStatus = bookingStatus;
        }

        public String getCoachType() { return coachType; }
        public int getAvailableSeats() { return availableSeats; }
        public int getTotalSeats() { return totalSeats; }
        public BigDecimal getFare() { return fare; }
        public String getBookingStatus() { return bookingStatus; }
    }

    public int getScheduleId() { return scheduleId; }
    public void setScheduleId(int scheduleId) { this.scheduleId = scheduleId; }
    public int getTrainId() { return trainId; }
    public void setTrainId(int trainId) { this.trainId = trainId; }
    public String getTrainNumber() { return trainNumber; }
    public void setTrainNumber(String trainNumber) { this.trainNumber = trainNumber; }
    public String getTrainName() { return trainName; }
    public void setTrainName(String trainName) { this.trainName = trainName; }
    public String getTrainType() { return trainType; }
    public void setTrainType(String trainType) { this.trainType = trainType; }
    public String getJourneyDate() { return journeyDate; }
    public void setJourneyDate(String journeyDate) { this.journeyDate = journeyDate; }
    public String getScheduleStatus() { return scheduleStatus; }
    public void setScheduleStatus(String scheduleStatus) { this.scheduleStatus = scheduleStatus; }
    public int getSourceStationId() { return sourceStationId; }
    public void setSourceStationId(int sourceStationId) { this.sourceStationId = sourceStationId; }
    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }
    public String getSourceName() { return sourceName; }
    public void setSourceName(String sourceName) { this.sourceName = sourceName; }
    public int getDestinationStationId() { return destinationStationId; }
    public void setDestinationStationId(int destinationStationId) { this.destinationStationId = destinationStationId; }
    public String getDestinationCode() { return destinationCode; }
    public void setDestinationCode(String destinationCode) { this.destinationCode = destinationCode; }
    public String getDestinationName() { return destinationName; }
    public void setDestinationName(String destinationName) { this.destinationName = destinationName; }
    public int getSrcStop() { return srcStop; }
    public void setSrcStop(int srcStop) { this.srcStop = srcStop; }
    public int getDstStop() { return dstStop; }
    public void setDstStop(int dstStop) { this.dstStop = dstStop; }
    public String getDepartureTime() { return departureTime; }
    public void setDepartureTime(String departureTime) { this.departureTime = departureTime; }
    public String getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(String arrivalTime) { this.arrivalTime = arrivalTime; }
    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
    public String getDurationFormatted() { return durationFormatted; }
    public void setDurationFormatted(String durationFormatted) { this.durationFormatted = durationFormatted; }
    public List<ClassAvailability> getClasses() { return classes; }
    public void setClasses(List<ClassAvailability> classes) { this.classes = classes; }
}
