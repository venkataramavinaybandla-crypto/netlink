// Role: Shared advance-window rule for every mode, reading the window from TransportMode.
// Inputs: TransportMode (advanceBookingDays), SeatingModel, departure and now.
// Output: BookingWindowException for past or too-far departures; otherwise silent success.
// Threats: Off-by-one at the window edge, accepting departure == now, null timestamps, duplicated day counts.
// Stack: java.time.LocalDateTime, netlink.model.TransportMode, netlink.booking.SeatingModel, netlink.exception.BookingWindowException
package netlink.booking;

import java.time.LocalDateTime;

import netlink.exception.BookingWindowException;
import netlink.model.TransportMode;

public abstract class AbstractBookingPolicy implements BookingPolicy {

    private final TransportMode mode;
    private final SeatingModel seatingModel;

    protected AbstractBookingPolicy(TransportMode mode, SeatingModel seatingModel) {
        if (mode == null || seatingModel == null) {
            throw new IllegalArgumentException("a booking policy needs a mode and a seating model");
        }
        this.mode = mode;
        this.seatingModel = seatingModel;
    }

    public TransportMode getMode() {
        return mode;
    }

    @Override
    public SeatingModel seatingModel() {
        return seatingModel;
    }

    @Override
    public void validateWindow(LocalDateTime departure, LocalDateTime now) throws BookingWindowException {
        if (departure == null || now == null) {
            throw new BookingWindowException("booking needs both a departure and the current time");
        }
        if (!departure.isAfter(now)) {
            throw new BookingWindowException(mode.getDisplayName() + " departure " + departure
                    + " has already departed (now " + now + ")");
        }
        LocalDateTime limit = now.plusDays(mode.getAdvanceBookingDays());
        if (departure.isAfter(limit)) {
            throw new BookingWindowException(mode.getDisplayName() + " booking for " + departure
                    + " is beyond the " + mode.getAdvanceBookingDays() + "-day window (last allowed "
                    + limit + ")");
        }
    }
}
