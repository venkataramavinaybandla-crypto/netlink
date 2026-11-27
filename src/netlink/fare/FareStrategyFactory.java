// Role: Registry and factory building the decorated fare chain (base, time-of-day, category) per mode.
// Inputs: TransportMode and PassengerCategory; a Supplier per mode registered in an EnumMap.
// Output: A composed FareStrategy, or ValidationException for an unregistered mode or null argument.
// Threats: Missing registration for a new mode, concurrent register/read races, chain order swapped, null supplier.
// Stack: java.util.EnumMap, java.util.Map, java.util.function.Supplier, netlink.model.TransportMode, netlink.model.PassengerCategory, netlink.model.Validation, netlink.exception.ValidationException
package netlink.fare;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import netlink.exception.ValidationException;
import netlink.model.PassengerCategory;
import netlink.model.TransportMode;
import netlink.model.Validation;

public final class FareStrategyFactory {

    private final Map<TransportMode, Supplier<FareStrategy>> registry = new EnumMap<>(TransportMode.class);

    /** Factory with the three built-in modes registered. */
    public FareStrategyFactory() {
        this(true);
    }

    /**
     * @param registerDefaults false builds an empty registry, which is how an unregistered mode
     *                         (the extensibility failure path) can be exercised in tests.
     */
    public FareStrategyFactory(boolean registerDefaults) {
        if (registerDefaults) {
            register(TransportMode.BUS, BusFareStrategy::new);
            register(TransportMode.METRO, MetroFareStrategy::new);
            register(TransportMode.TRAM, TramFareStrategy::new);
        }
    }

    /** Registers or replaces the base strategy for a mode; a new mode needs no service edits. */
    public synchronized void register(TransportMode mode, Supplier<FareStrategy> supplier) {
        try {
            Validation.requireNonNull(mode, "fare mode");
            Validation.requireNonNull(supplier, "fare strategy supplier");
        } catch (ValidationException validation) {
            throw new IllegalArgumentException(validation.getMessage(), validation);
        }
        registry.put(mode, supplier);
    }

    public boolean isRegistered(TransportMode mode) {
        if (mode == null) {
            return false;
        }
        synchronized (this) {
            return registry.containsKey(mode);
        }
    }

    /** Base fare, then time-of-day adjustment, then category discount, for one mode and category. */
    public FareStrategy forMode(TransportMode mode, PassengerCategory category) throws ValidationException {
        Validation.requireNonNull(mode, "fare mode");
        Validation.requireNonNull(category, "passenger category");
        Supplier<FareStrategy> supplier;
        synchronized (this) {
            supplier = registry.get(mode);
        }
        if (supplier == null) {
            throw new ValidationException("no fare strategy registered for mode " + mode);
        }
        FareStrategy base = supplier.get();
        if (base == null) {
            throw new ValidationException("registered fare strategy produced null for mode " + mode);
        }
        return new CategoryDiscountDecorator(new TimeOfDayFareDecorator(base), category);
    }

    /** Base strategy chain for adults, used where no passenger is known yet. */
    public FareStrategy forMode(TransportMode mode) throws ValidationException {
        return forMode(mode, PassengerCategory.ADULT);
    }
}
