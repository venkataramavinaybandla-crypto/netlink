// Role: Bus stage fare: flat 10.00 for the first 5 km plus 2.00 per additional kilometre.
// Inputs: A Leg whose distanceKm drives the stage count.
// Output: Unrounded BigDecimal fare (10.00, 12.00 for 5.01 km, 18.00 for 9 km).
// Threats: Charging the extra stage at exactly 5 km, truncating the partial kilometre, null distance, negative fare.
// Stack: java.math.BigDecimal, java.math.RoundingMode, netlink.exception.ValidationException, netlink.model.Leg
package netlink.fare;

import java.math.BigDecimal;
import java.math.RoundingMode;

import netlink.exception.ValidationException;
import netlink.model.Leg;

public final class BusFareStrategy implements FareStrategy {

    public static final BigDecimal BASE_FARE = new BigDecimal("10.00");
    public static final BigDecimal PER_ADDITIONAL_KM = new BigDecimal("2.00");
    public static final BigDecimal INCLUDED_KM = new BigDecimal("5");

    @Override
    public BigDecimal fare(Leg leg) {
        if (leg == null) {
            throw new IllegalArgumentException("leg must not be null");
        }
        BigDecimal distance = leg.getDistanceKm();
        if (distance == null || distance.signum() <= 0) {
            throw new IllegalArgumentException("bus fare needs a positive leg distance");
        }
        BigDecimal extraKm = distance.subtract(INCLUDED_KM);
        if (extraKm.signum() <= 0) {
            return BASE_FARE;
        }
        BigDecimal stages = extraKm.setScale(0, RoundingMode.CEILING);
        return BASE_FARE.add(stages.multiply(PER_ADDITIONAL_KM));
    }
}
