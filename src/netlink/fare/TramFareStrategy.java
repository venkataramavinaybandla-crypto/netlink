// Role: Flat tram fare of 15.00 per leg, independent of distance.
// Inputs: A Leg; only its presence is checked.
// Output: Constant unrounded BigDecimal fare 15.00.
// Threats: Silent distance-based drift into the flat rule, null leg accepted, early rounding.
// Stack: java.math.BigDecimal, netlink.model.Leg
package netlink.fare;

import java.math.BigDecimal;

import netlink.model.Leg;

public final class TramFareStrategy implements FareStrategy {

    public static final BigDecimal FLAT_FARE = new BigDecimal("15.00");

    @Override
    public BigDecimal fare(Leg leg) {
        if (leg == null) {
            throw new IllegalArgumentException("leg must not be null");
        }
        return FLAT_FARE;
    }
}
