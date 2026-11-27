// Role: End-to-end demo: book, restart, cancel, buy a pass, use it, restart again and verify persistence.
// Inputs: Scripted console sessions on one temp data folder, MutableClock starting 2026-12-01T06:00.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Script drift from menu prompts, unflushed state between sessions, wallet math errors.
// Stack: java.nio.file.Files, java.nio.file.Path, java.time.LocalDateTime, netlink.model.PassType, netlink.model.PaymentStatus-free checks, netlink.model.Ticket, netlink.model.TicketStatus, netlink.model.TravelPass, netlink.service.ServiceRegistry, netlink.test.BookingTests, netlink.test.MutableClock, netlink.test.PersistenceTests, netlink.test.UiTests
package netlink.test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import netlink.model.Ticket;
import netlink.model.TicketStatus;
import netlink.service.ServiceRegistry;

public final class EndToEndTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);

    private EndToEndTests() {
    }

    public static void run() {
        TestRunner.check("Console demo: book, restart, cancel, pass, restart with data intact", () -> {
            Path directory = Files.createTempDirectory("netlink-e2e-");
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry first = ServiceRegistry.create(directory, clock);
                String sessionOne = String.join("\n",
                        "1", "3", "P001", "0",
                        "1", "4", "50.00", "0",
                        "2", "1", "1", "7", "2", "2026-12-01 12:00", "1", "y", "0",
                        "2", "1", "2", "9", "1", "2026-12-01 12:00", "1", "y", "0",
                        "0");
                String outputOne = UiTests.runSession(first, clock, sessionOne);
                Assert.assertTrue(outputOne.contains("Rs 550.00"), "top-up shown: " + outputOne);
                Assert.assertTrue(outputOne.contains("Rs 540.00"), "bus fare debited");
                Assert.assertTrue(outputOne.contains("Bus 101"), "bus ticket receipt");
                Assert.assertTrue(outputOne.contains("Rs 486.00"), "metro fare debited");
                Assert.assertTrue(outputOne.contains("Rs 54.00"), "metro total");
                UiTests.assertFriendly(outputOne);

                clock.set(LocalDateTime.of(2026, 12, 1, 10, 0));
                ServiceRegistry second = ServiceRegistry.create(directory, clock);
                String sessionTwo = String.join("\n",
                        "1", "3", "P001", "0",
                        "1", "1", "0",
                        "4", "1",
                        "2", "2", "y",
                        "2", "2", "y",
                        "0",
                        "1", "3", "P003", "0",
                        "5", "2", "1", "y", "0",
                        "2", "1", "2", "3", "1", "2026-12-01 12:00", "1", "y", "0",
                        "5", "3", "0",
                        "0");
                String outputTwo = UiTests.runSession(second, clock, sessionTwo);
                Assert.assertTrue(outputTwo.contains("Rs 486.00"), "wallet after restart");
                Assert.assertTrue(outputTwo.contains("CONFIRMED"), "tickets listed");
                Assert.assertTrue(outputTwo.contains("Rs 43.20"), "metro refund");
                Assert.assertTrue(outputTwo.contains("Rs 529.20"), "wallet after refund");
                Assert.assertTrue(outputTwo.contains("already CANCELLED"), "second cancel message");
                Assert.assertTrue(outputTwo.contains("Rs 400.00"), "pass purchase debited");
                Assert.assertTrue(outputTwo.contains("covered by pass"), "pass coverage in search");
                Assert.assertTrue(outputTwo.contains("Rs 0.00"), "free covered ticket");
                Assert.assertTrue(outputTwo.contains("active"), "pass listed as active");
                UiTests.assertFriendly(outputTwo);

                ServiceRegistry third = ServiceRegistry.create(directory, clock);
                BookingTests.assertMoney("529.20",
                        third.findPassenger("P001").orElseThrow().getWallet().balance());
                BookingTests.assertMoney("400.00",
                        third.findPassenger("P003").orElseThrow().getWallet().balance());
                Assert.assertEquals(3, third.tickets().findAll().size(), "three tickets");
                Assert.assertEquals(TicketStatus.CANCELLED, third.tickets().findAll().get(1).getStatus(),
                        "metro ticket stayed cancelled");
                Assert.assertEquals(1, third.passes().findAll().size(), "one pass");
                Assert.assertEquals(0, third.loadReport().warnings().size(),
                        "warnings: " + third.loadReport().warnings());
            } finally {
                PersistenceTests.deleteTree(directory);
            }
        });
    }
}
