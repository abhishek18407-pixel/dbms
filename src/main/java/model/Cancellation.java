package model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class Cancellation {
    private int cancellationId;
    private int bookingId;
    private Timestamp cancellationDate;
    private BigDecimal refundAmount;
    private String cancellationReason;

    public Cancellation() {}

    public int getCancellationId() { return cancellationId; }
    public void setCancellationId(int cancellationId) { this.cancellationId = cancellationId; }
    public int getBookingId() { return bookingId; }
    public void setBookingId(int bookingId) { this.bookingId = bookingId; }
    public Timestamp getCancellationDate() { return cancellationDate; }
    public void setCancellationDate(Timestamp cancellationDate) { this.cancellationDate = cancellationDate; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
}
