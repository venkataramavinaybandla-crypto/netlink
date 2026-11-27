// Role: Signals invalid input rejected at the boundary or in a domain constructor.
// Inputs: The offending field name, the rejected value and the rule it broke.
// Output: A checked exception that stops invalid state from entering the model.
// Threats: Null, blank, negative, zero-capacity or out-of-range values slipping past checks.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class ValidationException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(message);
    }

    public ValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
