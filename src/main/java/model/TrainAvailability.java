package model;

import java.math.BigDecimal;

/**
 * Represents live seat availability, fare, and booking status for a specific
 * train schedule and travel class.
 */
public class TrainAvailability {
    private int scheduleId;
    private int trainId;
    private String trainNumber;
    private String trainName;
    private String journeyDate;
    private String coachType;
    private int totalSeats;
    private int bookedSeats;
    private int availableSeats;
    private BigDecimal fare;
    private String bookingStatus;

    public TrainAvailability() {}

    public TrainAvailability(
            int scheduleId,
            int trainId,
            String coachType,
            int totalSeats,
            int bookedSeats,
            int availableSeats,
            BigDecimal fare,
            String bookingStatus) {
        this.scheduleId = scheduleId;
        this.trainId = trainId;
        this.coachType = coachType;
        this.totalSeats = totalSeats;
        this.bookedSeats = bookedSeats;
        this.availableSeats = availableSeats;
        this.fare = fare;
        this.bookingStatus = bookingStatus;
    }

    public int getScheduleId() { return scheduleId; }
    public void setScheduleId(int scheduleId) { this.scheduleId = scheduleId; }
    public int getTrainId() { return trainId; }
    public void setTrainId(int trainId) { this.trainId = trainId; }
    public String getTrainNumber() { return trainNumber; }
    public void setTrainNumber(String trainNumber) { this.trainNumber = trainNumber; }
    public String getTrainName() { return trainName; }
    public void setTrainName(String trainName) { this.trainName = trainName; }
    public String getJourneyDate() { return journeyDate; }
    public void setJourneyDate(String journeyDate) { this.journeyDate = journeyDate; }
    public String getCoachType() { return coachType; }
    public void setCoachType(String coachType) { this.coachType = coachType; }
    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }
    public int getBookedSeats() { return bookedSeats; }
    public void setBookedSeats(int bookedSeats) { this.bookedSeats = bookedSeats; }
    public int getAvailableSeats() { return availableSeats; }
    public void setAvailableSeats(int availableSeats) { this.availableSeats = availableSeats; }
    public BigDecimal getFare() { return fare; }
    public void setFare(BigDecimal fare) { this.fare = fare; }
    public String getBookingStatus() { return bookingStatus; }
    public void setBookingStatus(String bookingStatus) { this.bookingStatus = bookingStatus; }
}
