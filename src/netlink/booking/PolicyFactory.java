// Role: Per-mode registry that hands out booking and cancellation policies.
// Inputs: TransportMode in register/forBooking/forCancellation lookups.
// Output: The registered policy, or ValidationException when a mode has none.
// Threats: Unregistered new mode, booking and cancellation policies drifting apart, concurrent register races.
// Stack: java.util.EnumMap, java.util.Map, netlink.model.TransportMode, netlink.exception.ValidationException
package netlink.booking;

import java.util.EnumMap;
import java.util.Map;

import netlink.exception.ValidationException;
import netlink.model.TransportMode;

public final class PolicyFactory {

    private final Map<TransportMode, BookingPolicy> bookingPolicies = new EnumMap<>(TransportMode.class);
    private final Map<TransportMode, CancellationPolicy> cancellationPolicies =
            new EnumMap<>(TransportMode.class);

    public PolicyFactory() {
        this(true);
    }

    /** @param registerDefaults false builds an empty registry so the unregistered-mode path is testable. */
    public PolicyFactory(boolean registerDefaults) {
        if (registerDefaults) {
            register(TransportMode.BUS, new BusBookingPolicy(), new BusCancellationPolicy());
            register(TransportMode.METRO, new MetroBookingPolicy(), new MetroCancellationPolicy());
            register(TransportMode.TRAM, new TramBookingPolicy(), new TramCancellationPolicy());
        }
    }

    public synchronized void register(TransportMode mode, BookingPolicy booking, CancellationPolicy cancellation) {
        if (mode == null || booking == null || cancellation == null) {
            throw new IllegalArgumentException("a policy registration needs a mode and both policies");
        }
        bookingPolicies.put(mode, booking);
        cancellationPolicies.put(mode, cancellation);
    }

    public BookingPolicy forBooking(TransportMode mode) throws ValidationException {
        if (mode == null) {
            throw new ValidationException("booking mode must not be null");
        }
        BookingPolicy policy;
        synchronized (this) {
            policy = bookingPolicies.get(mode);
        }
        if (policy == null) {
            throw new ValidationException("no booking policy registered for mode " + mode);
        }
        return policy;
    }

    public CancellationPolicy forCancellation(TransportMode mode) throws ValidationException {
        if (mode == null) {
            throw new ValidationException("cancellation mode must not be null");
        }
        CancellationPolicy policy;
        synchronized (this) {
            policy = cancellationPolicies.get(mode);
        }
        if (policy == null) {
            throw new ValidationException("no cancellation policy registered for mode " + mode);
        }
        return policy;
    }
}
