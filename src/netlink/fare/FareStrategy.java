// Role: Contract for one transport mode's raw fare rule before time and category adjustments.
// Inputs: A Leg carrying mode, distanceKm and departure time.
// Output: Unrounded BigDecimal fare in INR (decorators and FareCalculator round later).
// Threats: Negative or null fares, strategies that round early and hide decorator drift, shared mutable state.
// Stack: java.math.BigDecimal, netlink.model.Leg
package netlink.fare;

import java.math.BigDecimal;

import netlink.model.Leg;

public interface FareStrategy {

    /** Base fare for one leg, unrounded, never negative. */
    BigDecimal fare(Leg leg);
}
