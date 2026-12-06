package model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class Booking {
    private int bookingId;
    private int userId;
    private int scheduleId;
    private String pnr;
    private int sourceStationId;
    private int destinationStationId;
    private Timestamp bookingDate;
    private BigDecimal totalFare;
    private String bookingStatus;

    public Booking() {}

    public int getBookingId() { return bookingId; }
    public void setBookingId(int bookingId) { this.bookingId = bookingId; }
    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }
    public int getScheduleId() { return scheduleId; }
    public void setScheduleId(int scheduleId) { this.scheduleId = scheduleId; }
    public String getPnr() { return pnr; }
    public void setPnr(String pnr) { this.pnr = pnr; }
    public int getSourceStationId() { return sourceStationId; }
    public void setSourceStationId(int sourceStationId) { this.sourceStationId = sourceStationId; }
    public int getDestinationStationId() { return destinationStationId; }
    public void setDestinationStationId(int destinationStationId) { this.destinationStationId = destinationStationId; }
    public Timestamp getBookingDate() { return bookingDate; }
    public void setBookingDate(Timestamp bookingDate) { this.bookingDate = bookingDate; }
    public BigDecimal getTotalFare() { return totalFare; }
    public void setTotalFare(BigDecimal totalFare) { this.totalFare = totalFare; }
    public String getBookingStatus() { return bookingStatus; }
    public void setBookingStatus(String bookingStatus) { this.bookingStatus = bookingStatus; }
}
