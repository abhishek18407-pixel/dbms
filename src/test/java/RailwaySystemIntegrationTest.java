import org.junit.Test;
import util.FareCalculator;
import util.PasswordUtil;
import util.ValidationUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.Assert.*;

/**
 * Unit tests for core business logic (password hashing, validation, fare & refund calculation).
 * Run full DB + concurrency integration tests via util.SystemVerifier after loading database.sql.
 */
public class RailwaySystemIntegrationTest {

    @Test
    public void testBCryptHashingAndVerification() {
        String hash = PasswordUtil.hashPassword("Secret@123");
        assertNotNull(hash);
        assertTrue(hash.startsWith("$2a$"));
        assertTrue(PasswordUtil.verifyPassword("Secret@123", hash));
        assertFalse(PasswordUtil.verifyPassword("WrongPass", hash));
    }

    @Test
    public void testFareCalculationScaling() {
        BigDecimal slFare = FareCalculator.calculateFarePerPassenger("SL", "Express", 1, 3);
        BigDecimal ac2Fare = FareCalculator.calculateFarePerPassenger("2A", "Express", 1, 3);
        assertTrue(ac2Fare.compareTo(slFare) > 0);
    }

    @Test
    public void testRefundPolicyCalculation() {
        BigDecimal fare = new BigDecimal("1000.00");
        BigDecimal refund3Days = FareCalculator.calculateRefundAmount(fare, LocalDate.now().plusDays(3), LocalTime.of(10, 0));
        assertEquals(new BigDecimal("900.00"), refund3Days);

        BigDecimal refundPast = FareCalculator.calculateRefundAmount(fare, LocalDate.now().minusDays(1), LocalTime.of(10, 0));
        assertEquals(new BigDecimal("0.00"), refundPast);
    }

    @Test
    public void testServerSideValidation() {
        assertTrue(ValidationUtil.isValidEmail("student@college.edu"));
        assertFalse(ValidationUtil.isValidEmail("bad-email"));
        assertTrue(ValidationUtil.isValidPhone("9876543210"));
        assertFalse(ValidationUtil.isValidPhone("123"));
        assertTrue(ValidationUtil.isValidStationCode("SBC"));
        assertTrue(ValidationUtil.isValidCoachType("3A"));
        assertFalse(ValidationUtil.isValidCoachType("INVALID"));
    }
}
