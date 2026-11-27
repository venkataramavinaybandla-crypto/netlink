// Role: Signals that a payment or refund did not complete.
// Inputs: Method name, amount and reason in the message, plus optional gateway-style cause.
// Output: A checked exception that forces the caller to release reserved seats.
// Threats: Swallowing this leaves seats booked with no money taken (phantom booking).
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class PaymentFailedException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public PaymentFailedException(String message) {
        super(message);
    }

    public PaymentFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
