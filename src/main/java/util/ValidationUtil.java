package util;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Server-side input validation helpers.
 */
public final class ValidationUtil {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9]{10,15}$");
    private static final Pattern STATION_CODE_PATTERN = Pattern.compile("^[A-Z0-9]{2,10}$");
    private static final Pattern TRAIN_NUM_PATTERN = Pattern.compile("^[0-9]{4,6}$");

    private static final Set<String> VALID_COACH_TYPES = Set.of("1A", "2A", "3A", "SL", "CC", "EC");
    private static final Set<String> VALID_TRAIN_TYPES = Set.of(
            "Rajdhani", "Shatabdi", "Vande Bharat", "Superfast", "Express", "Duronto", "Mail"
    );
    private static final Set<String> VALID_PAYMENT_METHODS = Set.of("UPI", "CARD", "NET_BANKING", "CASH");
    private static final Set<String> VALID_GENDERS = Set.of("MALE", "FEMALE", "OTHER");

    private ValidationUtil() {
    }

    public static boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }

    public static boolean isValidEmail(String email) {
        return !isBlank(email) && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static boolean isValidPhone(String phone) {
        return !isBlank(phone) && PHONE_PATTERN.matcher(phone.trim()).matches();
    }

    public static boolean isValidPassword(String password) {
        return password != null && password.length() >= 6;
    }

    public static boolean isValidStationCode(String code) {
        return !isBlank(code) && STATION_CODE_PATTERN.matcher(code.trim().toUpperCase()).matches();
    }

    public static boolean isValidTrainNumber(String num) {
        return !isBlank(num) && TRAIN_NUM_PATTERN.matcher(num.trim()).matches();
    }

    public static boolean isValidCoachType(String type) {
        return !isBlank(type) && VALID_COACH_TYPES.contains(type.trim().toUpperCase());
    }

    public static boolean isValidTrainType(String type) {
        return !isBlank(type) && VALID_TRAIN_TYPES.contains(type.trim());
    }

    public static boolean isValidPaymentMethod(String method) {
        return !isBlank(method) && VALID_PAYMENT_METHODS.contains(method.trim().toUpperCase());
    }

    public static boolean isValidGender(String gender) {
        return !isBlank(gender) && VALID_GENDERS.contains(gender.trim().toUpperCase());
    }
}
