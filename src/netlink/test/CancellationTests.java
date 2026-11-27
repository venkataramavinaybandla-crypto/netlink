// Role: Verifies refund tiers per mode, cancellation guards, multi-leg refunds and concurrent cancels.
// Inputs: Shared BookingTests fixture, MutableClock times around the 12:00 departure, seed routes.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Off-by-one refund tiers, double refunds, seats freed twice, flaky thread assertions.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, java.util.concurrent.atomic.AtomicInteger, netlink.exception.InvalidTicketStateException, netlink.exception.ValidationException, netlink.model.PassengerCategory, netlink.model.Ticket, netlink.model.TicketStatus, netlink.test.Assert, netlink.test.BookingTests, netlink.test.TestRunner
package netlink.test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.exception.InvalidTicketStateException;
import netlink.exception.ValidationException;
import netlink.model.PassengerCategory;
import netlink.model.Ticket;
import netlink.model.TicketStatus;

public final class CancellationTests {

    private static final LocalDateTime DEPARTURE = BookingTests.DEPARTURE;

    private CancellationTests() {
    }

    private static void checkBusRefund(String cancelAt, String expectedRefund, int refundCalls)
            throws Exception {
        BookingTests.Fixture fixture = new BookingTests.Fixture();
        Ticket ticket = BookingTests.book(fixture,
                BookingTests.leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE));
        fixture.clock.set(LocalDateTime.parse(cancelAt));
        Ticket cancelled = fixture.service.cancel(ticket.getId(), ticket.getPassengerId());
        BookingTests.assertMoney(expectedRefund, cancelled.getRefundAmount());
        Assert.assertEquals(refundCalls, fixture.payment.refundCount(), "refund calls at " + cancelAt);
        Assert.assertEquals(TicketStatus.CANCELLED, cancelled.getStatus(), "status at " + cancelAt);
    }

    private static void checkMetroRefund(String cancelAt, String expectedRefund) throws Exception {
        BookingTests.Fixture fixture = new BookingTests.Fixture();
        Ticket ticket = BookingTests.book(fixture,
                BookingTests.leg(fixture.route("RED"), "AIRPORT", "TECHPARK", "6", 12, DEPARTURE));
        BookingTests.assertMoney("27.00", ticket.getTotalPaid());
        fixture.clock.set(LocalDateTime.parse(cancelAt));
        Ticket cancelled = fixture.service.cancel(ticket.getId(), ticket.getPassengerId());
        BookingTests.assertMoney(expectedRefund, cancelled.getRefundAmount());
    }

    private static void checkTramRefund(String cancelAt, String expectedRefund) throws Exception {
        BookingTests.Fixture fixture = new BookingTests.Fixture();
        Ticket ticket = BookingTests.book(fixture,
                BookingTests.leg(fixture.route("TRAM1"), "OLDTOWN", "MARKET", "3", 9, DEPARTURE));
        BookingTests.assertMoney("15.00", ticket.getTotalPaid());
        fixture.clock.set(LocalDateTime.parse(cancelAt));
        Ticket cancelled = fixture.service.cancel(ticket.getId(), ticket.getPassengerId());
        BookingTests.assertMoney(expectedRefund, cancelled.getRefundAmount());
    }

    public static void run() {
        TestRunner.check("Bus refund tiers: 9.00, 5.00, 5.00, then 0.00 with no refund call", () -> {
            checkBusRefund("2026-12-01T10:00:00", "9.00", 1);
            checkBusRefund("2026-12-01T10:00:01", "5.00", 1);
            checkBusRefund("2026-12-01T11:30:00", "5.00", 1);
            checkBusRefund("2026-12-01T11:30:01", "0.00", 0);
        });

        TestRunner.check("Metro refund tiers: 21.60, 10.80, 10.80, then 0.00", () -> {
            checkMetroRefund("2026-12-01T11:00:00", "21.60");
            checkMetroRefund("2026-12-01T11:00:01", "10.80");
            checkMetroRefund("2026-12-01T11:45:00", "10.80");
            checkMetroRefund("2026-12-01T11:45:01", "0.00");
        });

        TestRunner.check("Tram refund tiers: 11.25 at one hour, 0.00 a second later", () -> {
            checkTramRefund("2026-12-01T11:00:00", "11.25");
            checkTramRefund("2026-12-01T11:00:01", "0.00");
        });

        TestRunner.check("Cancelling at or after departure throws InvalidTicketStateException", () -> {
            BookingTests.Fixture fixture = new BookingTests.Fixture();
            Ticket ticket = BookingTests.book(fixture,
                    BookingTests.leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE));
            fixture.clock.set(DEPARTURE);
            Assert.assertThrows(InvalidTicketStateException.class,
                    () -> fixture.service.cancel(ticket.getId(), ticket.getPassengerId()),
                    "cancel at departure time");
            fixture.clock.set(DEPARTURE.plusMinutes(30));
            Assert.assertThrows(InvalidTicketStateException.class,
                    () -> fixture.service.cancel(ticket.getId(), ticket.getPassengerId()),
                    "cancel after departure");
            Assert.assertEquals(0, fixture.payment.refundCount(), "no refund on a departed ticket");
        });

        TestRunner.check("Two-leg metro ticket 54.00 refunds 43.20 at 10:50 and 32.40 at 11:30", () -> {
            BookingTests.Fixture first = new BookingTests.Fixture();
            LocalDateTime secondDeparture = LocalDateTime.of(2026, 12, 1, 12, 40);
            Ticket ticket = BookingTests.book(first,
                    BookingTests.leg(first.route("RED"), "AIRPORT", "CENTRAL", "10", 20, DEPARTURE),
                    BookingTests.leg(first.route("BLUE"), "CENTRAL", "STADIUM", "9", 18,
                            secondDeparture));
            BookingTests.assertMoney("54.00", ticket.getTotalPaid());
            first.clock.set(LocalDateTime.of(2026, 12, 1, 10, 50));
            Ticket cancelled = first.service.cancel(ticket.getId(), ticket.getPassengerId());
            BookingTests.assertMoney("43.20", cancelled.getRefundAmount());

            BookingTests.Fixture second = new BookingTests.Fixture();
            Ticket other = BookingTests.book(second,
                    BookingTests.leg(second.route("RED"), "AIRPORT", "CENTRAL", "10", 20, DEPARTURE),
                    BookingTests.leg(second.route("BLUE"), "CENTRAL", "STADIUM", "9", 18,
                            secondDeparture));
            second.clock.set(LocalDateTime.of(2026, 12, 1, 11, 30));
            Ticket mixed = second.service.cancel(other.getId(), other.getPassengerId());
            BookingTests.assertMoney("32.40", mixed.getRefundAmount());
        });

        TestRunner.check("Mixed bus and metro ticket 37.00 refunds 30.60 at 10:00", () -> {
            BookingTests.Fixture fixture = new BookingTests.Fixture();
            Ticket ticket = BookingTests.book(fixture,
                    BookingTests.leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE),
                    BookingTests.leg(fixture.route("BLUE"), "MARKET", "STADIUM", "6", 12,
                            DEPARTURE.plusMinutes(30)));
            BookingTests.assertMoney("37.00", ticket.getTotalPaid());
            fixture.clock.set(LocalDateTime.of(2026, 12, 1, 10, 0));
            Ticket cancelled = fixture.service.cancel(ticket.getId(), ticket.getPassengerId());
            BookingTests.assertMoney("30.60", cancelled.getRefundAmount());
        });

        TestRunner.check("Double cancel, wrong passenger and unknown ticket are rejected", () -> {
            BookingTests.Fixture fixture = new BookingTests.Fixture();
            Ticket ticket = BookingTests.book(fixture,
                    BookingTests.leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE));
            fixture.clock.set(LocalDateTime.of(2026, 12, 1, 10, 0));
            fixture.service.cancel(ticket.getId(), ticket.getPassengerId());
            Assert.assertThrows(InvalidTicketStateException.class,
                    () -> fixture.service.cancel(ticket.getId(), ticket.getPassengerId()),
                    "double cancel");
            Assert.assertEquals(1, fixture.payment.refundCount(), "refunded only once");
            Assert.assertThrows(ValidationException.class,
                    () -> fixture.service.cancel(ticket.getId(), "SOMEONE-ELSE"), "wrong passenger");
            Assert.assertThrows(ValidationException.class,
                    () -> fixture.service.cancel("TKT-999999", ticket.getPassengerId()),
                    "unknown ticket");
        });

        TestRunner.check("20 threads cancelling one ticket refund once and free one seat", () -> {
            BookingTests.Fixture fixture = new BookingTests.Fixture();
            Ticket ticket = BookingTests.book(fixture,
                    BookingTests.leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE));
            fixture.clock.set(LocalDateTime.of(2026, 12, 1, 10, 0));
            Assert.assertEquals(39, fixture.vehicle("BUS101").availableCount(DEPARTURE), "one seat held");

            int threads = 20;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch gate = new CountDownLatch(1);
            AtomicInteger cancelled = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();
            List<Future<?>> futures = new ArrayList<>();
            try {
                for (int index = 0; index < threads; index++) {
                    futures.add(pool.submit(() -> {
                        gate.await(5, TimeUnit.SECONDS);
                        try {
                            fixture.service.cancel(ticket.getId(), ticket.getPassengerId());
                            cancelled.incrementAndGet();
                        } catch (InvalidTicketStateException expected) {
                            rejected.incrementAndGet();
                        }
                        return null;
                    }));
                }
                gate.countDown();
                for (Future<?> future : futures) {
                    future.get(30, TimeUnit.SECONDS);
                }
            } finally {
                pool.shutdownNow();
            }
            Assert.assertEquals(1, cancelled.get(), "exactly one successful cancel");
            Assert.assertEquals(19, rejected.get(), "every other cancel rejected");
            Assert.assertEquals(1, fixture.payment.refundCount(), "refund called once");
            Assert.assertEquals(40, fixture.vehicle("BUS101").availableCount(DEPARTURE),
                    "availability restored exactly once");
            Assert.assertEquals(TicketStatus.CANCELLED, fixture.tickets.findById(ticket.getId())
                    .orElseThrow().getStatus(), "ticket cancelled");
        });
    }
}
