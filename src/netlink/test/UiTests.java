// Role: Verifies table formatting, menu robustness, EOF shutdown, card masking through the UI and scripts.
// Inputs: Scripted console input, temp data directories, MutableClock at 2026-12-01T06:00.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Stack traces leaking, infinite prompts on EOF, card numbers echoed, script headers missing.
// Stack: java.io.ByteArrayInputStream, java.io.ByteArrayOutputStream, java.io.PrintStream, java.math.BigDecimal, java.nio.charset.StandardCharsets, java.nio.file.Files, java.nio.file.Path, java.time.LocalDateTime, java.util.List, java.util.stream.Stream, netlink.Main, netlink.model.PassengerCategory, netlink.persistence.PersistenceException-free registry, netlink.service.ServiceRegistry, netlink.test.MutableClock, netlink.test.PersistenceTests, netlink.ui.ConsoleIO, netlink.ui.Menu, netlink.ui.QuitSignal, netlink.ui.TableFormatter
package netlink.test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import netlink.Main;
import netlink.service.ServiceRegistry;
import netlink.ui.ConsoleIO;
import netlink.ui.Menu;
import netlink.ui.QuitSignal;
import netlink.ui.TableFormatter;

public final class UiTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);

    private UiTests() {
    }

    static String runSession(ServiceRegistry registry, MutableClock clock, String script)
            throws Exception {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);
        ConsoleIO io = new ConsoleIO(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8)),
                out);
        try {
            new Menu(registry, io, clock).run();
        } catch (QuitSignal quit) {
            // Expected when the script runs out.
        }
        out.flush();
        return captured.toString(StandardCharsets.UTF_8);
    }

    static String runMain(Path directory, MutableClock clock, String script) throws Exception {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);
        ConsoleIO io = new ConsoleIO(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8)),
                out);
        Main.run(directory, clock, io);
        out.flush();
        return captured.toString(StandardCharsets.UTF_8);
    }

    static void assertFriendly(String output) {
        Assert.assertTrue(!output.contains("Exception in thread"), "thread stack trace leaked");
        Assert.assertTrue(!output.contains("\tat "), "stack frame line leaked");
    }

    public static void run() {
        TestRunner.check("TableFormatter aligns ASCII columns and prints (none) when empty", () -> {
            Assert.assertEquals("(none)", TableFormatter.format(List.of("A"), List.of()).contains("(none)")
                    ? "(none)" : "missing", "empty marker");
            String narrow = TableFormatter.format(List.of("Id", "Name"),
                    List.of(List.of("P001", "Arjun"), List.of("P002", "Lakshmi")));
            String wide = TableFormatter.format(List.of("Id", "Name"),
                    List.of(List.of("P001", "A very long passenger name")));
            int narrowWidth = narrow.indexOf('\n');
            int wideWidth = wide.indexOf('\n');
            Assert.assertTrue(wideWidth > narrowWidth, "wide content widens the table");
            for (char character : (narrow + wide).toCharArray()) {
                Assert.assertTrue(character < 128, "non-ASCII character in table output");
            }
            Assert.assertEquals("Rs 10.00", TableFormatter.money(new BigDecimal("10")), "two decimals");
            Assert.assertEquals("Rs 54.00", TableFormatter.money(new BigDecimal("54.00")),
                    "two decimals kept");
        });

        TestRunner.check("Menu survives bad input, unknown ids, bad dates and past departures", () -> {
            Path directory = Files.createTempDirectory("netlink-ui-");
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry registry = ServiceRegistry.create(directory, clock);
                String script = String.join("\n",
                        "abc",
                        "9",
                        "1",
                        "3",
                        "P999",
                        "0",
                        "2",
                        "1",
                        "99",
                        "1",
                        "7",
                        "2",
                        "not-a-date",
                        "2026-11-30 12:00",
                        "0",
                        "1",
                        "3",
                        "P001",
                        "0",
                        "1",
                        "5",
                        "2",
                        "not-a-upi",
                        "0",
                        "3",
                        "1",
                        "7",
                        "2",
                        "2026-11-30 12:00",
                        "1",
                        "y",
                        "0");
                String output = runSession(registry, clock, script);
                Assert.assertTrue(output.contains("Enter a number between 0 and 5."), "bad number message");
                Assert.assertTrue(output.contains("Unknown passenger P999."), "unknown passenger message");
                Assert.assertTrue(output.contains("Enter a date and time as yyyy-MM-dd HH:mm."),
                        "bad date message");
                Assert.assertTrue(output.contains("Select a passenger first"), "passenger guard");
                Assert.assertTrue(output.contains("invalid UPI id"), "UPI validation message");
                Assert.assertTrue(output.contains("has already departed"), "window message");
                Assert.assertTrue(output.contains("Goodbye."), "clean exit");
                assertFriendly(output);
            } finally {
                PersistenceTests.deleteTree(directory);
            }
        });

        TestRunner.check("EOF mid-flow exits 0 and keeps the flushed state", () -> {
            Path directory = Files.createTempDirectory("netlink-ui-");
            try {
                MutableClock clock = new MutableClock(T0);
                String script = String.join("\n",
                        "1",
                        "3",
                        "P001",
                        "0",
                        "1",
                        "4",
                        "50.00",
                        "0");
                int exitCode = Main.run(directory, clock,
                        new ConsoleIO(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8)),
                                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8)));
                Assert.assertEquals(0, exitCode, "EOF exit code");
                ServiceRegistry reopened = ServiceRegistry.create(directory, clock);
                BookingTests.assertMoney("550.00",
                        reopened.findPassenger("P001").orElseThrow().getWallet().balance());
            } finally {
                PersistenceTests.deleteTree(directory);
            }
        });

        TestRunner.check("Card entered through the UI stays masked everywhere", () -> {
            Path directory = Files.createTempDirectory("netlink-ui-");
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry registry = ServiceRegistry.create(directory, clock);
                String script = String.join("\n",
                        "1",
                        "3",
                        "P001",
                        "0",
                        "1",
                        "5",
                        "3",
                        "4111111111111111",
                        "0",
                        "2",
                        "1",
                        "1",
                        "7",
                        "2",
                        "2026-12-01 12:00",
                        "1",
                        "y",
                        "0",
                        "0");
                String output = runSession(registry, clock, script);
                Assert.assertTrue(output.contains("****1111"), "masked card shown");
                Assert.assertTrue(!output.contains("4111111111111111"), "full card echoed");
                try (Stream<Path> listing = Files.list(directory)) {
                    for (Path file : listing.toList()) {
                        Assert.assertTrue(!Files.readString(file).contains("4111111111111111"),
                                file.getFileName() + " leaks the card number");
                    }
                }
                assertFriendly(output);
            } finally {
                PersistenceTests.deleteTree(directory);
            }
        });

        TestRunner.check("Scripts exist with the 5-line header", () -> {
            List<String> shell = List.of("scripts/run.sh", "scripts/test.sh");
            for (String path : shell) {
                List<String> lines = Files.readAllLines(Path.of(path), StandardCharsets.UTF_8);
                Assert.assertTrue(lines.get(0).startsWith("#!"), path + " has no shebang");
                assertHeader(lines.subList(1, 6), "#", path);
            }
            List<String> batch = List.of("scripts/run.bat", "scripts/test.bat");
            for (String path : batch) {
                List<String> lines = Files.readAllLines(Path.of(path), StandardCharsets.UTF_8);
                assertHeader(lines.subList(1, 6), "REM", path);
            }
        });
    }

    private static void assertHeader(List<String> lines, String prefix, String path) {
        String[] labels = {"Role:", "Inputs:", "Output:", "Threats:", "Stack:"};
        Assert.assertEquals(5, lines.size(), path + " header length");
        for (int index = 0; index < labels.length; index++) {
            Assert.assertTrue(lines.get(index).startsWith(prefix + " " + labels[index]),
                    path + " line " + (index + 1) + " should start with " + prefix + " " + labels[index]);
        }
    }
}
