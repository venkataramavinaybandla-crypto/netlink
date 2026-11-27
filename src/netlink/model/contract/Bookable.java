// Role: Common contract for anything that can allocate and free capacity on a departure.
// Inputs: A LocalDateTime departure and an optional requested seat number.
// Output: Availability answers and a SeatAllocation on reserve; release frees it.
// Threats: Races between availability check and reserve (overbooking), double release, null departure.
// Stack: java.time.LocalDateTime, netlink.booking.SeatAllocation, netlink.exception.SeatUnavailableException, netlink.exception.ValidationException
package netlink.model.contract;

import java.time.LocalDateTime;

import netlink.booking.SeatAllocation;
import netlink.exception.SeatUnavailableException;
import netlink.exception.ValidationException;

public interface Bookable {

    boolean hasAvailability(LocalDateTime departure);

    int availableCount(LocalDateTime departure);

    SeatAllocation reserve(LocalDateTime departure, Integer requestedSeat)
            throws SeatUnavailableException, ValidationException;

    void release(SeatAllocation allocation);
}
