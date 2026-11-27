// Role: Cost function used as the edge weight for the CHEAPEST search criteria.
// Inputs: A Leg (route, stops, distanceKm, travelMinutes, departure).
// Output: A non-negative BigDecimal cost for that leg.
// Threats: Returning null or a negative cost, which breaks Dijkstra ordering; double used for money.
// Stack: java.math.BigDecimal, netlink.model.Leg
package netlink.network;

import java.math.BigDecimal;

import netlink.model.Leg;

public interface LegCostEstimator {

    BigDecimal cost(Leg leg);
}
