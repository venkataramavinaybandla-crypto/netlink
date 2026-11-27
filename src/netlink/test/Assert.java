// Role: Minimal assertion helpers for the hand-written NetLink test suite (no JUnit).
// Inputs: Expected and actual values, a boolean condition, or an action expected to throw a type.
// Output: AssertionError with expected-vs-actual detail on failure; nothing on success.
// Threats: Silent passes on wrong exception types, equals() on scale-sensitive BigDecimal, unhelpful messages.
// Stack: java.lang.Objects, java.lang.String, java.lang.AssertionError
package netlink.test;

import java.util.Objects;

public final class Assert {

    /** Action that may throw anything, so tests can assert checked exceptions. */
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    private Assert() {
    }

    public static void assertEquals(Object expected, Object actual) {
        assertEquals(expected, actual, "values differ");
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + " (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    public static void assertEquals(long expected, long actual) {
        assertEquals(expected, actual, "values differ");
    }

    public static void assertEquals(long expected, long actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertTrue(boolean condition) {
        assertTrue(condition, "expected condition to be true");
    }

    public static <T extends Throwable> T assertThrows(Class<T> expectedType, ThrowingRunnable action) {
        return assertThrows(expectedType, action, "expected " + expectedType.getSimpleName());
    }

    public static <T extends Throwable> T assertThrows(Class<T> expectedType, ThrowingRunnable action,
            String message) {
        try {
            action.run();
        } catch (Throwable thrown) {
            if (expectedType.isInstance(thrown)) {
                return expectedType.cast(thrown);
            }
            throw new AssertionError(message + ": wrong exception type (expected: "
                    + expectedType.getName() + ", actual: " + thrown.getClass().getName()
                    + " - " + thrown.getMessage() + ")", thrown);
        }
        throw new AssertionError(message + ": nothing was thrown");
    }
}
