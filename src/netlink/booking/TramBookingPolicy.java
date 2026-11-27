// Role: Tram booking policy: numbered seats and the TransportMode.TRAM advance window.
// Inputs: Departure and current LocalDateTime supplied by the booking service.
// Output: A 2-day window check and SeatingModel.NUMBERED.
// Threats: Hardcoding the window differently from TransportMode.TRAM, seat numbering assumed for counted modes.
// Stack: netlink.booking.AbstractBookingPolicy, netlink.booking.SeatingModel, netlink.model.TransportMode
package netlink.booking;

import netlink.model.TransportMode;

public final class TramBookingPolicy extends AbstractBookingPolicy {

    public TramBookingPolicy() {
        super(TransportMode.TRAM, SeatingModel.NUMBERED);
    }
}
