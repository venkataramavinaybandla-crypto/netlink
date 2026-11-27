// Role: A purchased travel pass with a half-open validity window and a mode scope.
// Inputs: passenger id, PassType, validFrom, price; validTo is derived from the type's duration.
// Output: A PASS-000001 identified entity answering isValidAt and covers(mode).
// Threats: Off-by-one at validTo, scope ignored on coverage, clock skew, price drift from PassType.
// Stack: java.math.BigDecimal, java.math.RoundingMode, java.time.LocalDateTime, java.util.concurrent.atomic.AtomicLong, netlink.exception.ValidationException, netlink.model.contract.Identifiable
package netlink.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;

public final class TravelPass implements Identifiable {

    private static final AtomicLong SEQUENCE = new AtomicLong();

    private final String id;
    private final String passengerId;
    private final PassType type;
    private final LocalDateTime validFrom;
    private final LocalDateTime validTo;
    private final BigDecimal price;

    public TravelPass(String passengerId, PassType type, LocalDateTime validFrom, BigDecimal price)
            throws ValidationException {
        this("PASS-" + String.format("%06d", SEQUENCE.incrementAndGet()), passengerId, type, validFrom,
                validFrom.plusDays(type == null ? 0 : type.getDurationDays()), price);
    }

    private TravelPass(String id, String passengerId, PassType type, LocalDateTime validFrom,
            LocalDateTime validTo, BigDecimal price) throws ValidationException {
        this.id = id;
        this.passengerId = Validation.requireText(passengerId, "pass passenger id");
        this.type = Validation.requireNonNull(type, "pass type");
        this.validFrom = Validation.requireNonNull(validFrom, "pass valid from");
        this.validTo = Validation.requireNonNull(validTo, "pass valid to");
        Validation.requireNonNull(price, "pass price");
        if (price.signum() < 0) {
            throw new ValidationException("pass price must not be negative, got " + price);
        }
        this.price = price.setScale(2, RoundingMode.HALF_UP);
    }

    /** Restore factory for persistence: keeps the stored id and validity window. */
    public static TravelPass restore(String id, String passengerId, PassType type, LocalDateTime validFrom,
            LocalDateTime validTo, BigDecimal price) throws ValidationException {
        if (id == null || !id.matches("PASS-\\d{6,}")) {
            throw new ValidationException("invalid pass id " + id);
        }
        TravelPass pass = new TravelPass(id, passengerId, type, validFrom, validTo, price);
        long value = Long.parseLong(id.substring(5));
        SEQUENCE.updateAndGet(current -> Math.max(current, value));
        return pass;
    }

    @Override
    public String getId() {
        return id;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public PassType getType() {
        return type;
    }

    public LocalDateTime getValidFrom() {
        return validFrom;
    }

    public LocalDateTime getValidTo() {
        return validTo;
    }

    public BigDecimal getPrice() {
        return price;
    }

    /** Valid from validFrom inclusive up to validTo exclusive. */
    public boolean isValidAt(LocalDateTime moment) {
        if (moment == null) {
            return false;
        }
        return !moment.isBefore(validFrom) && moment.isBefore(validTo);
    }

    public boolean covers(TransportMode mode) {
        return type.covers(mode);
    }

    @Override
    public String toString() {
        return "TravelPass[" + id + ", passenger=" + passengerId + ", " + type + ", " + validFrom
                + " -> " + validTo + ", price=" + price + "]";
    }
}
