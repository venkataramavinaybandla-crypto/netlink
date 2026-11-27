// Role: Runs every NetLink test class, prints PASS/FAIL per case and a final tally.
// Inputs: All netlink.test classes with a static run(): vehicles, schedules, search, fares, booking, cancellation, payments, passes, persistence, services, UI, end-to-end, concurrency.
// Output: Console report; process exit code 1 when any case fails, 0 when all pass.
// Threats: Swallowing failures so the exit code lies, a stuck concurrency test hanging the run.
// Stack: java.lang.System, java.lang.String, java.lang.Throwable
package netlink.test;

public final class TestRunner {

    private static int passed;
    private static int failed;

    private TestRunner() {
    }

    public static void main(String[] args) {
        System.out.println("NetLink test run");
        VehicleTests.run();
        ScheduleTests.run();
        RouteSearchTests.run();
        FareTests.run();
        BookingTests.run();
        CancellationTests.run();
        PaymentTests.run();
        PassTests.run();
        PaymentBookingTests.run();
        PersistenceTests.run();
        ServiceTests.run();
        UiTests.run();
        EndToEndTests.run();
        ConcurrencyTests.run();

        System.out.println();
        System.out.println("Total: " + (passed + failed) + " cases, " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.out.println("RESULT: FAIL");
            System.exit(1);
        }
        System.out.println("RESULT: PASS");
    }

    static void check(String name, Assert.ThrowingRunnable body) {
        try {
            body.run();
            passed++;
            System.out.println("PASS  " + name);
        } catch (Throwable thrown) {
            failed++;
            System.out.println("FAIL  " + name + " -> " + thrown.getClass().getSimpleName()
                    + ": " + thrown.getMessage());
        }
    }
}
