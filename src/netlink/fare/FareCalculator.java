// Role: Prices legs and journeys: base fare, time-of-day multiplier, category discount, then one rounding.
// Inputs: Legs, Journeys, Passenger or PassengerCategory, the FareStrategyFactory and a PassCoverage.
// Output: Rounded BigDecimal leg fares (scale 2, HALF_UP, never negative) and a FareBreakdown total.
// Threats: Rounding twice, discount before the time multiplier, null/distance-less leg, negative total, pass-covered leg charged.
// Stack: java.math.BigDecimal, java.math.RoundingMode, java.util.ArrayList, java.util.List, netlink.model.Leg, netlink.model.Journey, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.Validation, netlink.exception.ValidationException
package netlink.fare;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import netlink.exception.ValidationException;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.Validation;

public final class FareCalculator {

    /** Minimum payable fare; no leg is ever negative. */
    public static final BigDecimal MINIMUM_FARE = new BigDecimal("0.00");

    private final FareStrategyFactory factory;
    private final PassCoverage passCoverage;

    public FareCalculator(FareStrategyFactory factory) {
        this(factory, NoPassCoverage.INSTANCE);
    }

    public FareCalculator(FareStrategyFactory factory, PassCoverage passCoverage) {
        if (factory == null || passCoverage == null) {
            throw new IllegalArgumentException("a fare calculator needs a strategy factory and pass coverage");
        }
        this.factory = factory;
        this.passCoverage = passCoverage;
    }

    /** Rounds once to INR scale 2 HALF_UP, clamping negatives to the 0.00 minimum. */
    public static BigDecimal round(BigDecimal amount) throws ValidationException {
        Validation.requireNonNull(amount, "fare amount");
        if (amount.signum() < 0) {
            return MINIMUM_FARE;
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /** Priced fare for one leg, 0.00 when a travel pass covers it. */
    public BigDecimal legFare(Leg leg, Passenger passenger) throws ValidationException {
        Validation.requireNonNull(passenger, "fare passenger");
        validateLeg(leg);
        if (passCoverage.covers(passenger, leg)) {
            return MINIMUM_FARE;
        }
        return pricedLeg(leg, passenger.getCategory());
    }

    /** Priced fare for one leg for a category, ignoring pass coverage (used for ranking). */
    public BigDecimal legFare(Leg leg, PassengerCategory category) throws ValidationException {
        return pricedLeg(leg, category);
    }

    public FareBreakdown fare(Journey journey, Passenger passenger) throws ValidationException {
        Validation.requireNonNull(journey, "fare journey");
        Validation.requireNonNull(passenger, "fare passenger");
        List<BigDecimal> fares = new ArrayList<>();
        List<Boolean> covered = new ArrayList<>();
        BigDecimal total = MINIMUM_FARE;
        for (Leg leg : journey.getLegs()) {
            boolean isCovered = passCoverage.covers(passenger, leg);
            BigDecimal fare = isCovered ? MINIMUM_FARE : pricedLeg(leg, passenger.getCategory());
            covered.add(isCovered);
            fares.add(fare);
            total = total.add(fare);
        }
        return new FareBreakdown(fares, covered, total);
    }

    /** Exact priced total for a category, without pass coverage: the number CheapestRanker sorts on. */
    public BigDecimal fareTotal(Journey journey, PassengerCategory category) throws ValidationException {
        Validation.requireNonNull(journey, "fare journey");
        Validation.requireNonNull(category, "passenger category");
        BigDecimal total = MINIMUM_FARE;
        for (Leg leg : journey.getLegs()) {
            total = total.add(pricedLeg(leg, category));
        }
        return total;
    }

    private BigDecimal pricedLeg(Leg leg, PassengerCategory category) throws ValidationException {
        Validation.requireNonNull(category, "passenger category");
        validateLeg(leg);
        BigDecimal raw = factory.forMode(leg.getMode(), category).fare(leg);
        if (raw == null) {
            throw new ValidationException("fare strategy returned null for " + leg);
        }
        if (raw.signum() < 0) {
            throw new ValidationException("fare strategy returned a negative fare " + raw + " for " + leg);
        }
        return round(raw);
    }

    private static void validateLeg(Leg leg) throws ValidationException {
        Validation.requireNonNull(leg, "fare leg");
        Validation.requirePositive(leg.getDistanceKm(), "leg distanceKm");
        Validation.requireNonNull(leg.getDeparture(), "leg departure");
    }
}
