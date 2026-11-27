// Role: Integration tests: BookingService with the real PaymentService and pass-backed FareCalculator.
// Inputs: MutableClock at 2026-12-01T06:00, seed routes, wallet passengers, DAY/MONTHLY_METRO passes.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Coverage or refund wiring mistakes, leaks of seats on decline, flaky wallet contention counts.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, java.util.concurrent.atomic.AtomicInteger, netlink.booking.BookingService, netlink.booking.PolicyFactory, netlink.exception.PaymentFailedException, netlink.fare.FareCalculator, netlink.fare.FareStrategyFactory, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassType, netlink.model.PaymentStatus, netlink.model.Route, netlink.model.Ticket, netlink.model.Transaction, netlink.model.TransactionKind, netlink.model.Vehicle, netlink.network.NetworkGraph, netlink.payment.PassService, netlink.payment.PaymentService, netlink.persistence.SeedData, netlink.repository.PassRepository, netlink.repository.TicketRepository, netlink.repository.TransactionRepository, netlink.service.InMemoryVehicleRegistry
package netlink.test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.booking.BookingService;
import netlink.booking.PolicyFactory;
import netlink.exception.PaymentFailedException;
import netlink.fare.FareCalculator;
import netlink.fare.FareStrategyFactory;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassType;
import netlink.model.PaymentStatus;
import netlink.model.Route;
import netlink.model.Ticket;
import netlink.model.Transaction;
import netlink.model.TransactionKind;
import netlink.model.Vehicle;
import netlink.network.NetworkGraph;
import netlink.payment.PassService;
import netlink.payment.PaymentService;
import netlink.persistence.SeedData;
import netlink.repository.PassRepository;
import netlink.repository.TicketRepository;
import netlink.repository.TransactionRepository;
import netlink.service.InMemoryVehicleRegistry;

public final class PaymentBookingTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);
    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final LocalDateTime CANCEL_AT = LocalDateTime.of(2026, 12, 1, 10, 0);

    private PaymentBookingTests() {
    }

    static final class IntegrationFixture {

        final MutableClock clock;
        final TransactionRepository transactions;
        final PassRepository passes;
        final PaymentService payments;
        final PassService passService;
        final TicketRepository tickets;
        final NetworkGraph graph;
        final InMemoryVehicleRegistry registry;
        final BookingService service;

        IntegrationFixture() throws Exception {
            clock = new MutableClock(T0);
            transactions = new TransactionRepository();
            passes = new PassRepository();
            payments = new PaymentService(transactions, clock);
            passService = new PassService(passes, payments, clock);
            tickets = new TicketRepository();
            graph = SeedData.buildNetwork();
            registry = InMemoryVehicleRegistry.fromRoutes(new ArrayList<>(graph.getRoutes()));
            service = new BookingService(
                    new FareCalculator(new FareStrategyFactory(), passService),
                    new PolicyFactory(), registry, payments, tickets, clock);
        }

        Route route(String routeId) throws Exception {
            return graph.requireRoute(routeId);
        }

        Vehicle vehicle(String routeId) throws Exception {
            return registry.vehicleFor(route(routeId));
        }

        Leg leg(String routeId, String from, String to, String km, int minutes, LocalDateTime departure)
                throws Exception {
            return BookingTests.leg(route(routeId), from, to, km, minutes, departure);
        }
    }

    public static void run() {
        TestRunner.check("Wallet booking debits 10.00 and cancel refunds 9.00 with two records", () -> {
            IntegrationFixture fixture = new IntegrationFixture();
            Passenger passenger = PassTests.walletPassenger("P-WALLET-BOOK", "500.00");
            Ticket ticket = fixture.service.book(passenger, BookingTests.journey(
                    fixture.leg("BUS101", "CENTRAL", "MARKET", "2", 8, DEPARTURE)));
            BookingTests.assertMoney("10.00", ticket.getTotalPaid());
            BookingTests.assertMoney("490.00", passenger.getWallet().balance());

            fixture.clock.set(CANCEL_AT);
            Ticket cancelled = fixture.service.cancel(ticket.getId(), passenger.getId());
            BookingTests.assertMoney("9.00", cancelled.getRefundAmount());
            BookingTests.assertMoney("499.00", passenger.getWallet().balance());

            List<Transaction> recorded = fixture.transactions.findByPassenger(passenger.getId());
            Assert.assertEquals(2, recorded.size(), "charge plus refund");
            Assert.assertEquals(TransactionKind.CHARGE, recorded.get(0).getKind(), "first is the charge");
            Assert.assertEquals(TransactionKind.REFUND, recorded.get(1).getKind(), "second is the refund");
            Assert.assertEquals(PaymentStatus.REFUNDED, recorded.get(1).getStatus(), "wallet refund settles");
        });

        TestRunner.check("A DAY pass makes the metro leg free and its cancellation refunds nothing", () -> {
            IntegrationFixture fixture = new IntegrationFixture();
            Passenger passenger = PassTests.walletPassenger("P-PASS-BOOK", "500.00");
            fixture.passService.purchase(passenger, PassType.DAY);
            BookingTests.assertMoney("400.00", passenger.getWallet().balance());

            Ticket ticket = fixture.service.book(passenger, BookingTests.journey(
                    fixture.leg("RED", "AIRPORT", "TECHPARK", "6", 12, DEPARTURE)));
            BookingTests.assertMoney("0.00", ticket.getTotalPaid());
            Assert.assertEquals("NO-CHARGE", ticket.getPaymentReference(), "free ride reference");
            BookingTests.assertMoney("400.00", passenger.getWallet().balance());
            Assert.assertEquals(299, fixture.vehicle("RED").availableCount(DEPARTURE),
                    "seat still reserved");

            fixture.clock.set(CANCEL_AT);
            Ticket cancelled = fixture.service.cancel(ticket.getId(), passenger.getId());
            BookingTests.assertMoney("0.00", cancelled.getRefundAmount());
            BookingTests.assertMoney("400.00", passenger.getWallet().balance());
            Assert.assertEquals(1, fixture.transactions.findByPassenger(passenger.getId()).size(),
                    "only the pass purchase was charged");
        });

        TestRunner.check("DAY pass boundary: free at 05:59, full 27.00 at 06:00", () -> {
            IntegrationFixture fixture = new IntegrationFixture();
            Passenger passenger = PassTests.walletPassenger("P-BOUNDARY", "500.00");
            fixture.passService.purchase(passenger, PassType.DAY);

            Ticket covered = fixture.service.book(passenger, BookingTests.journey(
                    fixture.leg("RED", "AIRPORT", "TECHPARK", "6", 12,
                            LocalDateTime.of(2026, 12, 2, 5, 59))));
            BookingTests.assertMoney("0.00", covered.getTotalPaid());
            Ticket charged = fixture.service.book(passenger, BookingTests.journey(
                    fixture.leg("RED", "AIRPORT", "TECHPARK", "6", 12,
                            LocalDateTime.of(2026, 12, 2, 6, 0))));
            BookingTests.assertMoney("27.00", charged.getTotalPaid());
            BookingTests.assertMoney("373.00", passenger.getWallet().balance());
        });

        TestRunner.check("MONTHLY_METRO covers only the metro leg of a mixed ticket", () -> {
            IntegrationFixture fixture = new IntegrationFixture();
            Passenger passenger = PassTests.walletPassenger("P-MIXED-BOOK", "2000.00");
            fixture.passService.purchase(passenger, PassType.MONTHLY_METRO);
            BookingTests.assertMoney("1000.00", passenger.getWallet().balance());

            Ticket ticket = fixture.service.book(passenger, BookingTests.journey(
                    fixture.leg("BUS101", "CENTRAL", "MARKET", "2", 8, DEPARTURE),
                    fixture.leg("BLUE", "MARKET", "STADIUM", "6", 12, DEPARTURE.plusMinutes(30))));
            BookingTests.assertMoney("10.00", ticket.getTotalPaid());
            BookingTests.assertMoney("990.00", passenger.getWallet().balance());

            fixture.clock.set(CANCEL_AT);
            Ticket cancelled = fixture.service.cancel(ticket.getId(), passenger.getId());
            BookingTests.assertMoney("9.00", cancelled.getRefundAmount());
            BookingTests.assertMoney("999.00", passenger.getWallet().balance());
        });

        TestRunner.check("A declined payment releases the seat and records FAILED", () -> {
            IntegrationFixture fixture = new IntegrationFixture();
            Passenger passenger = PassTests.walletPassenger("P-DECLINED", "5.00");
            Assert.assertThrows(PaymentFailedException.class,
                    () -> fixture.service.book(passenger, BookingTests.journey(
                            fixture.leg("BUS101", "CENTRAL", "MARKET", "2", 8, DEPARTURE))),
                    "wallet too small");
            Assert.assertEquals(40, fixture.vehicle("BUS101").availableCount(DEPARTURE), "seat released");
            Assert.assertEquals(0, fixture.tickets.findAll().size(), "no ticket");
            BookingTests.assertMoney("5.00", passenger.getWallet().balance());
            List<Transaction> recorded = fixture.transactions.findByPassenger(passenger.getId());
            Assert.assertEquals(1, recorded.size(), "one failed record");
            Assert.assertEquals(PaymentStatus.FAILED, recorded.get(0).getStatus(), "failed status");
        });

        TestRunner.check("One wallet of 100.00 funds exactly 10 of 20 concurrent bookings", () -> {
            IntegrationFixture fixture = new IntegrationFixture();
            Passenger passenger = PassTests.walletPassenger("P-CONTENTION", "100.00");
            int threads = 20;
            AtomicInteger booked = new AtomicInteger();
            AtomicInteger declined = new AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch gate = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>();
            try {
                for (int index = 0; index < threads; index++) {
                    futures.add(pool.submit(() -> {
                        gate.await(5, TimeUnit.SECONDS);
                        try {
                            fixture.service.book(passenger, BookingTests.journey(
                                    fixture.leg("BUS101", "CENTRAL", "MARKET", "2", 8, DEPARTURE)));
                            booked.incrementAndGet();
                        } catch (PaymentFailedException expected) {
                            declined.incrementAndGet();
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
            Assert.assertEquals(10, booked.get(), "successful bookings");
            Assert.assertEquals(10, declined.get(), "declined bookings");
            BookingTests.assertMoney("0.00", passenger.getWallet().balance());
            Assert.assertEquals(30, fixture.vehicle("BUS101").availableCount(DEPARTURE), "availability");
            int successes = 0;
            int failures = 0;
            for (Transaction transaction : fixture.transactions.findByPassenger(passenger.getId())) {
                if (transaction.getStatus() == PaymentStatus.SUCCESS) {
                    successes++;
                } else if (transaction.getStatus() == PaymentStatus.FAILED) {
                    failures++;
                }
            }
            Assert.assertEquals(10, successes, "SUCCESS records");
            Assert.assertEquals(10, failures, "FAILED records");
        });
    }
}
