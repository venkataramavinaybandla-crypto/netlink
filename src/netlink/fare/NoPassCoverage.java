// Role: Default PassCoverage that covers no leg, used until Phase 5 installs the real pass service.
// Inputs: Passenger and Leg, both ignored.
// Output: Always false, so every leg is charged normally.
// Threats: Being mistaken for pass support and leaving fares uncollected, null arguments accepted silently.
// Stack: netlink.model.Passenger, netlink.model.Leg
package netlink.fare;

import netlink.model.Leg;
import netlink.model.Passenger;

public final class NoPassCoverage implements PassCoverage {

    public static final NoPassCoverage INSTANCE = new NoPassCoverage();

    public NoPassCoverage() {
    }

    @Override
    public boolean covers(Passenger passenger, Leg leg) {
        return false;
    }
}
