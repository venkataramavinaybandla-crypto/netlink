// Role: Metro booking policy: counted capacity and the TransportMode.METRO advance window.
// Inputs: Departure and current LocalDateTime supplied by the booking service.
// Output: A 1-day window check and SeatingModel.COUNTED.
// Threats: Hardcoding the window differently from TransportMode.METRO, seat numbers leaking into counted mode.
// Stack: netlink.booking.AbstractBookingPolicy, netlink.booking.SeatingModel, netlink.model.TransportMode
package netlink.booking;

import netlink.model.TransportMode;

public final class MetroBookingPolicy extends AbstractBookingPolicy {

    public MetroBookingPolicy() {
        super(TransportMode.METRO, SeatingModel.COUNTED);
    }
}
