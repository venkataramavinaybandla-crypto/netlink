// Role: Placeholder CHEAPEST estimator that costs a leg by distance only, until Phase 3 fares exist.
// Inputs: A non-null Leg.
// Output: The leg's distanceKm as its cost.
// Threats: Null leg, assuming distance equals fare (Phase 3 must replace this estimator).
// Stack: java.math.BigDecimal, java.util.Objects, netlink.model.Leg
package netlink.network;

import java.math.BigDecimal;
import java.util.Objects;

import netlink.model.Leg;

public final class DistanceCostEstimator implements LegCostEstimator {

    @Override
    public BigDecimal cost(Leg leg) {
        Objects.requireNonNull(leg, "leg");
        return leg.getDistanceKm();
    }
}
