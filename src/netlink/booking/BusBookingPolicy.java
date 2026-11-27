// Role: Bus booking policy: numbered seats and the TransportMode.BUS advance window.
// Inputs: Departure and current LocalDateTime supplied by the booking service.
// Output: A 7-day window check and SeatingModel.NUMBERED.
// Threats: Hardcoding the window differently from TransportMode.BUS, seat numbering assumed for counted modes.
// Stack: netlink.booking.AbstractBookingPolicy, netlink.booking.SeatingModel, netlink.model.TransportMode
package netlink.booking;

import netlink.model.TransportMode;

public final class BusBookingPolicy extends AbstractBookingPolicy {

    public BusBookingPolicy() {
        super(TransportMode.BUS, SeatingModel.NUMBERED);
    }
}
