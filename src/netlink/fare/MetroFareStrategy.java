// Role: Metro distance-slab fare: 0-2 km 10.00, 2-5 20.00, 5-12 30.00, 12-21 40.00, above 21 50.00.
// Inputs: A Leg whose distanceKm selects the slab.
// Output: Unrounded BigDecimal fare for that slab.
// Threats: Off-by-one at slab edges (2.00 km must stay at 10.00), null distance, negative or zero distance.
// Stack: java.math.BigDecimal, netlink.model.Leg
package netlink.fare;

import java.math.BigDecimal;

import netlink.model.Leg;

public final class MetroFareStrategy implements FareStrategy {

    private static final BigDecimal TWO_KM = new BigDecimal("2");
    private static final BigDecimal FIVE_KM = new BigDecimal("5");
    private static final BigDecimal TWELVE_KM = new BigDecimal("12");
    private static final BigDecimal TWENTY_ONE_KM = new BigDecimal("21");

    private static final BigDecimal FIRST_SLAB = new BigDecimal("10.00");
    private static final BigDecimal SECOND_SLAB = new BigDecimal("20.00");
    private static final BigDecimal THIRD_SLAB = new BigDecimal("30.00");
    private static final BigDecimal FOURTH_SLAB = new BigDecimal("40.00");
    private static final BigDecimal FIFTH_SLAB = new BigDecimal("50.00");

    @Override
    public BigDecimal fare(Leg leg) {
        if (leg == null) {
            throw new IllegalArgumentException("leg must not be null");
        }
        BigDecimal distance = leg.getDistanceKm();
        if (distance == null || distance.signum() <= 0) {
            throw new IllegalArgumentException("metro fare needs a positive leg distance");
        }
        if (distance.compareTo(TWO_KM) <= 0) {
            return FIRST_SLAB;
        }
        if (distance.compareTo(FIVE_KM) <= 0) {
            return SECOND_SLAB;
        }
        if (distance.compareTo(TWELVE_KM) <= 0) {
            return THIRD_SLAB;
        }
        if (distance.compareTo(TWENTY_ONE_KM) <= 0) {
            return FOURTH_SLAB;
        }
        return FIFTH_SLAB;
    }
}
