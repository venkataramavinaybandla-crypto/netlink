// Role: Decides whether a passenger's travel pass already covers a leg, making it free.
// Inputs: Passenger (for pass ids and category) and the Leg being priced.
// Output: true when the leg must be charged 0.00; Phase 5 supplies the pass-backed implementation.
// Threats: Wrong mode scope, expired pass accepted, null passenger/leg, coverage silently overlapping.
// Stack: netlink.model.Passenger, netlink.model.Leg
package netlink.fare;

import netlink.model.Leg;
import netlink.model.Passenger;

public interface PassCoverage {

    boolean covers(Passenger passenger, Leg leg);
}
