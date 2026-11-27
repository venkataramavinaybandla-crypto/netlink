// Role: Signals a failure reading or writing NetLink data files.
// Inputs: File path, operation and the underlying IOException.
// Output: A checked exception that keeps a broken save/load visible to the caller.
// Threats: Half-written CSV files, lost cause chains, corrupted lines crashing the whole load.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class PersistenceException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public PersistenceException(String message) {
        super(message);
    }

    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
