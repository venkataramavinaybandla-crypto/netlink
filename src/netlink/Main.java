// Role: NetLink entry point: picks the data directory, creates the registry, prints warnings and starts the menu.
// Inputs: Optional data directory argument, the system clock, stdin/stdout.
// Output: The console UI, load warnings, exit code 1 on startup failure, code 0 on normal/EOF exit.
// Threats: Ugly stack traces on startup failure, unflushed data on exit, wrong default data folder.
// Stack: java.nio.file.Path, java.time.Clock, netlink.exception.PersistenceException, netlink.persistence.LoadReport, netlink.service.ServiceRegistry, netlink.ui.ConsoleIO, netlink.ui.Menu, netlink.ui.QuitSignal
package netlink;

import java.nio.file.Path;
import java.time.Clock;

import netlink.exception.PersistenceException;
import netlink.service.ServiceRegistry;
import netlink.ui.ConsoleIO;
import netlink.ui.Menu;
import netlink.ui.QuitSignal;

public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Path dataDir = Path.of(args.length > 0 ? args[0] : "data");
        ConsoleIO io = new ConsoleIO(System.in, System.out);
        int exitCode = run(dataDir, Clock.systemDefaultZone(), io);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    /** Runs one session; returns the process exit code. */
    public static int run(Path dataDir, Clock clock, ConsoleIO io) {
        ServiceRegistry registry;
        try {
            registry = ServiceRegistry.create(dataDir, clock);
        } catch (PersistenceException failure) {
            io.println(failure.getMessage());
            return 1;
        } catch (Exception failure) {
            io.println("Startup failed: " + failure.getClass().getSimpleName() + ": "
                    + failure.getMessage());
            return 1;
        }

        for (String warning : registry.loadReport().warnings()) {
            io.println("Data warning: " + warning);
        }
        io.println("NetLink - CityConnect public transport");
        io.println("Data folder: " + registry.dataDir());

        try {
            new Menu(registry, io, clock).run();
        } catch (QuitSignal quit) {
            io.println();
            io.println("Input closed. Goodbye.");
        }
        return 0;
    }
}
