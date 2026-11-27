// Role: Checked base exception for every NetLink business failure.
// Inputs: Human-readable failure message and an optional underlying cause.
// Output: A checked exception carrying message and cause to the caller (never swallowed).
// Threats: Blank messages hiding the real failure, cause chains dropped during wrapping.
// Stack: java.lang.Exception
package netlink.exception;

public class NetLinkException extends Exception {

    private static final long serialVersionUID = 1L;

    public NetLinkException(String message) {
        super(message);
    }

    public NetLinkException(String message, Throwable cause) {
        super(message, cause);
    }
}
