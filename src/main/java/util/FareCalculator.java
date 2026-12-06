package util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Computes ticket fares based on route segment length, train type, and coach class,
 * as well as cancellation refund amounts based on hours remaining before departure.
 */
public final class FareCalculator {

    private static final Map<String, Double> CLASS_BASE_PER_STOP = Map.of(
            "SL", 220.0,
            "3A", 560.0,
            "2A", 820.0,
            "1A", 1380.0,
            "CC", 420.0,
            "EC", 840.0
    );

    private static final Map<String, Double> TRAIN_MULTIPLIER = Map.of(
            "Express", 1.00,
            "Mail", 0.95,
            "Superfast", 1.15,
            "Duronto", 1.25,
            "Shatabdi", 1.30,
            "Rajdhani", 1.40,
            "Vande Bharat", 1.45
    );

    private FareCalculator() {
    }

    public static class FareBreakdown {
        private final BigDecimal baseFarePerPassenger;
        private final BigDecimal baseFareTotal;
        private final BigDecimal reservationChargePerPassenger;
        private final BigDecimal reservationChargesTotal;
        private final BigDecimal convenienceFee;
        private final BigDecimal gstAmount;
        private final BigDecimal totalFare;
        private final int passengerCount;

        public FareBreakdown(
                BigDecimal baseFarePerPassenger,
                BigDecimal baseFareTotal,
                BigDecimal reservationChargePerPassenger,
                BigDecimal reservationChargesTotal,
                BigDecimal convenienceFee,
                BigDecimal gstAmount,
                BigDecimal totalFare,
                int passengerCount) {
            this.baseFarePerPassenger = baseFarePerPassenger;
            this.baseFareTotal = baseFareTotal;
            this.reservationChargePerPassenger = reservationChargePerPassenger;
            this.reservationChargesTotal = reservationChargesTotal;
            this.convenienceFee = convenienceFee;
            this.gstAmount = gstAmount;
            this.totalFare = totalFare;
            this.passengerCount = passengerCount;
        }

        public BigDecimal getBaseFarePerPassenger() { return baseFarePerPassenger; }
        public BigDecimal getBaseFareTotal() { return baseFareTotal; }
        public BigDecimal getReservationChargePerPassenger() { return reservationChargePerPassenger; }
        public BigDecimal getReservationChargesTotal() { return reservationChargesTotal; }
        public BigDecimal getConvenienceFee() { return convenienceFee; }
        public BigDecimal getGstAmount() { return gstAmount; }
        public BigDecimal getTotalFare() { return totalFare; }
        public int getPassengerCount() { return passengerCount; }
    }

    public static BigDecimal calculateFarePerPassenger(String coachType, String trainType, int srcStop, int dstStop) {
        int stops = Math.max(1, dstStop - srcStop);
        double classRate = CLASS_BASE_PER_STOP.getOrDefault(coachType.toUpperCase(), 300.0);
        double trainFactor = TRAIN_MULTIPLIER.getOrDefault(trainType, 1.0);
        double raw = stops * classRate * trainFactor;
        return BigDecimal.valueOf(raw).setScale(2, RoundingMode.HALF_UP);
    }

    public static FareBreakdown calculateBookingFareBreakdown(
            String coachType, String trainType, int srcStop, int dstStop, int passengerCount) {
        int count = Math.max(1, passengerCount);
        String cls = coachType.trim().toUpperCase();

        BigDecimal basePerPax = calculateFarePerPassenger(cls, trainType, srcStop, dstStop);
        BigDecimal baseTotal = basePerPax.multiply(BigDecimal.valueOf(count)).setScale(2, RoundingMode.HALF_UP);

        BigDecimal resPerPax;
        if ("1A".equals(cls)) {
            resPerPax = new BigDecimal("60.00");
        } else if ("2A".equals(cls) || "3A".equals(cls) || "EC".equals(cls)) {
            resPerPax = new BigDecimal("40.00");
        } else {
            resPerPax = new BigDecimal("20.00");
        }
        BigDecimal resTotal = resPerPax.multiply(BigDecimal.valueOf(count)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal convenienceFee = new BigDecimal("25.00");

        BigDecimal gstAmount = "SL".equals(cls)
                ? new BigDecimal("0.00")
                : baseTotal.add(resTotal).multiply(new BigDecimal("0.05")).setScale(2, RoundingMode.HALF_UP);

        BigDecimal total = baseTotal.add(resTotal).add(convenienceFee).add(gstAmount).setScale(2, RoundingMode.HALF_UP);
        return new FareBreakdown(basePerPax, baseTotal, resPerPax, resTotal, convenienceFee, gstAmount, total, count);
    }

    public static BigDecimal calculateRefundAmount(BigDecimal totalFare, LocalDate journeyDate, LocalTime departureTime) {
        LocalTime dep = departureTime != null ? departureTime : LocalTime.of(6, 0);
        LocalDateTime departureDt = LocalDateTime.of(journeyDate, dep);
        long hoursLeft = ChronoUnit.HOURS.between(LocalDateTime.now(), departureDt);

        double refundRate;
        if (hoursLeft >= 48) {
            refundRate = 0.90;
        } else if (hoursLeft >= 12) {
            refundRate = 0.75;
        } else if (hoursLeft > 0) {
            refundRate = 0.50;
        } else {
            refundRate = 0.00;
        }
        return totalFare.multiply(BigDecimal.valueOf(refundRate)).setScale(2, RoundingMode.HALF_UP);
    }
}
