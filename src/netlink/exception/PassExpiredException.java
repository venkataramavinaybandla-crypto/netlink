// Role: Signals use of a travel pass whose validity or mode scope does not cover the ride.
// Inputs: Pass id, pass type and travel date in the message.
// Output: A checked exception; the fare stays payable by another method.
// Threats: Expiry checked on the wrong day boundary or ignoring the mode scope of a pass.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class PassExpiredException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public PassExpiredException(String message) {
        super(message);
    }

    public PassExpiredException(String message, Throwable cause) {
        super(message, cause);
    }
}
