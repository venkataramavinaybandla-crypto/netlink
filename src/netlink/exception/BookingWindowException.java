// Role: Signals a booking outside the mode's advance window or after departure.
// Inputs: Requested departure, current time and the allowed advance days in the message.
// Output: A checked exception for the booking service to surface to the user.
// Threats: Boundary errors at exactly now or exactly the window edge, unzoned time comparisons.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class BookingWindowException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public BookingWindowException(String message) {
        super(message);
    }

    public BookingWindowException(String message, Throwable cause) {
        super(message, cause);
    }
}
