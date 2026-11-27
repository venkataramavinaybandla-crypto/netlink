// Role: Signals a wallet debit larger than the available balance.
// Inputs: Requested amount and current balance in the message.
// Output: A checked exception; the wallet balance is left untouched.
// Threats: Partial debit or balance going negative when the check is not inside the lock.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class InsufficientBalanceException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public InsufficientBalanceException(String message) {
        super(message);
    }

    public InsufficientBalanceException(String message, Throwable cause) {
        super(message, cause);
    }
}
