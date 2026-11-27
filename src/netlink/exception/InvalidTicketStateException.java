// Role: Signals an operation on a ticket in the wrong state (cancel a cancelled ticket, etc.).
// Inputs: Ticket id and the current versus required status in the message.
// Output: A checked exception that stops double cancellation or double completion.
// Threats: Double refunds and double seat release when state is not re-checked under a lock.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class InvalidTicketStateException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public InvalidTicketStateException(String message) {
        super(message);
    }

    public InvalidTicketStateException(String message, Throwable cause) {
        super(message, cause);
    }
}
