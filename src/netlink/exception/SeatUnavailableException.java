// Role: Signals that a vehicle is full or a requested seat is already taken.
// Inputs: Vehicle id, departure and seat detail in the message.
// Output: A checked exception thrown from reserve() when allocation is impossible.
// Threats: Being caught and ignored, which would confirm a ticket with no seat (overbooking).
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class SeatUnavailableException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public SeatUnavailableException(String message) {
        super(message);
    }

    public SeatUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
