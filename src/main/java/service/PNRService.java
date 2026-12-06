package service;

import dao.BookingDAO;
import model.BookingDetails;
import util.ValidationUtil;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.regex.Pattern;

/**
 * Service for 10-digit unique PNR generation, PNR format validation, and PNR enquiry.
 */
public class PNRService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TEN_DIGIT_PNR = Pattern.compile("^[1-9][0-9]{9}$");
    private static final Pattern SAMPLE_PNR = Pattern.compile("^PNR[0-9]{6,9}$");

    private final BookingDAO bookingDAO;

    public PNRService() {
        this(new BookingDAO());
    }

    public PNRService(BookingDAO bookingDAO) {
        this.bookingDAO = bookingDAO;
    }

    /**
     * Generates a random 10-digit numeric PNR string (1000000000 - 9999999999).
     */
    public static String generateTenDigitCandidate() {
        long num = 1_000_000_000L + (Math.abs(RANDOM.nextLong()) % 9_000_000_000L);
        return String.valueOf(num);
    }

    public static boolean isValidPnrFormat(String pnr) {
        if (ValidationUtil.isBlank(pnr)) return false;
        String clean = pnr.trim().toUpperCase();
        return TEN_DIGIT_PNR.matcher(clean).matches() || SAMPLE_PNR.matcher(clean).matches();
    }

    public BookingDetails lookupPnr(String pnr) throws SQLException {
        if (!isValidPnrFormat(pnr)) {
            throw new IllegalArgumentException("Please enter a valid 10-digit PNR number (or sample PNR code).");
        }
        BookingDetails details = bookingDAO.getBookingDetailsByPnr(pnr.trim().toUpperCase());
        if (details == null) {
            throw new IllegalStateException("No booking found for PNR: " + pnr.trim().toUpperCase());
        }
        return details;
    }
}
