// Role: Shared constructor-input guards for NetLink domain classes.
// Inputs: Raw constructor arguments: identifiers, names, capacities, distances and counts.
// Output: The validated value, or a ValidationException naming the offending field.
// Threats: Null/blank ids, non-positive capacities or distances, negative ages slipping into the model.
// Stack: java.math.BigDecimal, netlink.exception.ValidationException
package netlink.model;

import java.math.BigDecimal;

import netlink.exception.ValidationException;

public final class Validation {

    private Validation() {
    }

    public static String requireText(String value, String field) throws ValidationException {
        if (value == null) {
            throw new ValidationException(field + " must not be null");
        }
        if (value.isBlank()) {
            throw new ValidationException(field + " must not be blank");
        }
        return value;
    }

    public static <T> T requireNonNull(T value, String field) throws ValidationException {
        if (value == null) {
            throw new ValidationException(field + " must not be null");
        }
        return value;
    }

    public static int requirePositive(int value, String field) throws ValidationException {
        if (value <= 0) {
            throw new ValidationException(field + " must be positive, got " + value);
        }
        return value;
    }

    public static int requireNonNegative(int value, String field) throws ValidationException {
        if (value < 0) {
            throw new ValidationException(field + " must not be negative, got " + value);
        }
        return value;
    }

    public static BigDecimal requirePositive(BigDecimal value, String field) throws ValidationException {
        if (value == null) {
            throw new ValidationException(field + " must not be null");
        }
        if (value.signum() <= 0) {
            throw new ValidationException(field + " must be positive, got " + value);
        }
        return value;
    }
}
