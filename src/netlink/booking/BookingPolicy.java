// Role: Per-mode booking rule contract: advance window validation and seating model.
// Inputs: Requested departure LocalDateTime, current LocalDateTime, and nothing else.
// Output: BookingWindowException when the departure is past or outside the window; a SeatingModel.
// Threats: Inclusive/exclusive window edge errors, a policy that silently accepts past departures.
// Stack: java.time.LocalDateTime, netlink.booking.SeatingModel, netlink.exception.BookingWindowException
package netlink.booking;

import java.time.LocalDateTime;

import netlink.exception.BookingWindowException;

public interface BookingPolicy {

    /** Requires now < departure <= now + mode advance days. */
    void validateWindow(LocalDateTime departure, LocalDateTime now) throws BookingWindowException;

    SeatingModel seatingModel();
}
