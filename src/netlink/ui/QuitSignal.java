// Role: Unchecked signal that unwinds the UI when stdin reaches EOF or the console disappears.
// Inputs: Nothing; thrown by ConsoleIO when no more input is available.
// Output: A RuntimeException that Menu's finally block turns into a flushed, exit-code-0 shutdown.
// Threats: Being caught by a generic RuntimeException guard and turning EOF into an error message.
// Stack: java.lang.RuntimeException
package netlink.ui;

public final class QuitSignal extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public QuitSignal() {
        super("input closed");
    }
}
