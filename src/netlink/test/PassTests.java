// Role: Verifies pass products, purchase flows, mode coverage, best-pass choice and expiry checks.
// Inputs: MutableClock at 2026-12-01T06:00, wallet-backed passengers, seed routes for legs.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Numeral drift against context.md 5.5, coverage leaking past validTo, flaky concurrent purchases.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.Optional, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, java.util.concurrent.atomic.AtomicInteger, netlink.exception.PassExpiredException, netlink.exception.PaymentFailedException, netlink.exception.ValidationException, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.PassType, netlink.model.TravelPass, netlink.payment.PassService, netlink.payment.PaymentService, netlink.repository.PassRepository, netlink.repository.TransactionRepository
package netlink.test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.exception.PassExpiredException;
import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.PassType;
import netlink.model.TravelPass;
import netlink.payment.PassService;
import netlink.payment.PaymentService;
import netlink.repository.PassRepository;
import netlink.repository.TransactionRepository;

public final class PassTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);
    private static final LocalDateTime NEXT_DAY_EDGE = LocalDateTime.of(2026, 12, 2, 6, 0);

    private PassTests() {
    }

    static final class PassFixture {

        final MutableClock clock;
        final PassRepository passes;
        final PaymentService payments;
        final PassService service;
        final BookingTests.Fixture network;

        PassFixture() throws Exception {
            clock = new MutableClock(T0);
            passes = new PassRepository();
            payments = new PaymentService(new TransactionRepository(), clock);
            service = new PassService(passes, payments, clock);
            network = new BookingTests.Fixture();
        }

        Leg leg(String routeId, String from, String to, String km, int minutes, LocalDateTime departure)
                throws Exception {
            return BookingTests.leg(network.route(routeId), from, to, km, minutes, departure);
        }
    }

    static Passenger walletPassenger(String id, String balance) throws Exception {
        return new Passenger(id, "Passenger " + id, 30, PassengerCategory.ADULT, new BigDecimal(balance));
    }

    public static void run() {
        TestRunner.check("Pass products match duration, price and scope", () -> {
            Assert.assertEquals(1, PassType.DAY.getDurationDays(), "DAY days");
            BookingTests.assertMoney("100.00", PassType.DAY.getPrice());
            Assert.assertTrue(PassType.DAY.covers(netlink.model.TransportMode.BUS), "DAY all modes");
            Assert.assertEquals(7, PassType.WEEKLY.getDurationDays(), "WEEKLY days");
            BookingTests.assertMoney("500.00", PassType.WEEKLY.getPrice());
            Assert.assertEquals(30, PassType.MONTHLY.getDurationDays(), "MONTHLY days");
            BookingTests.assertMoney("1500.00", PassType.MONTHLY.getPrice());
            Assert.assertEquals(30, PassType.MONTHLY_METRO.getDurationDays(), "METRO days");
            BookingTests.assertMoney("1000.00", PassType.MONTHLY_METRO.getPrice());
            Assert.assertTrue(PassType.MONTHLY_METRO.covers(netlink.model.TransportMode.METRO),
                    "metro pass covers metro");
            Assert.assertTrue(!PassType.MONTHLY_METRO.covers(netlink.model.TransportMode.BUS),
                    "metro pass excludes bus");
            Assert.assertTrue(!PassType.MONTHLY_METRO.covers(netlink.model.TransportMode.TRAM),
                    "metro pass excludes tram");
        });

        TestRunner.check("Purchased passes derive validTo and charge the wallet", () -> {
            PassFixture fixture = new PassFixture();
            Passenger passenger = walletPassenger("P-DAY", "500.00");
            TravelPass day = fixture.service.purchase(passenger, PassType.DAY);
            Assert.assertEquals(LocalDateTime.of(2026, 12, 2, 6, 0), day.getValidTo(), "DAY validTo");
            BookingTests.assertMoney("400.00", passenger.getWallet().balance());

            Passenger monthly = walletPassenger("P-MONTH", "2000.00");
            TravelPass pass = fixture.service.purchase(monthly, PassType.MONTHLY);
            Assert.assertEquals(LocalDateTime.of(2026, 12, 31, 6, 0), pass.getValidTo(), "MONTHLY validTo");
        });

        TestRunner.check("A failed purchase leaves no pass and the wallet untouched", () -> {
            PassFixture fixture = new PassFixture();
            Passenger passenger = walletPassenger("P-POOR", "50.00");
            Assert.assertThrows(PaymentFailedException.class,
                    () -> fixture.service.purchase(passenger, PassType.DAY), "not enough money");
            BookingTests.assertMoney("50.00", passenger.getWallet().balance());
            Assert.assertEquals(0, fixture.passes.findByPassenger("P-POOR").size(), "no pass saved");
        });

        TestRunner.check("20 threads with 500.00 buy exactly 5 DAY passes", () -> {
            PassFixture fixture = new PassFixture();
            Passenger passenger = walletPassenger("P-RUSH", "500.00");
            int threads = 20;
            AtomicInteger bought = new AtomicInteger();
            AtomicInteger refused = new AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch gate = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>();
            try {
                for (int index = 0; index < threads; index++) {
                    futures.add(pool.submit(() -> {
                        gate.await(5, TimeUnit.SECONDS);
                        try {
                            fixture.service.purchase(passenger, PassType.DAY);
                            bought.incrementAndGet();
                        } catch (PaymentFailedException expected) {
                            refused.incrementAndGet();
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
            Assert.assertEquals(5, bought.get(), "passes bought");
            Assert.assertEquals(15, refused.get(), "purchases refused");
            BookingTests.assertMoney("0.00", passenger.getWallet().balance());
            Assert.assertEquals(5, fixture.passes.findByPassenger("P-RUSH").size(), "passes saved");
        });

        TestRunner.check("DAY covers all modes up to its exclusive validTo boundary", () -> {
            PassFixture fixture = new PassFixture();
            Passenger passenger = walletPassenger("P-COVER", "500.00");
            fixture.service.purchase(passenger, PassType.DAY);
            Leg metro = fixture.leg("RED", "AIRPORT", "TECHPARK", "6", 12,
                    LocalDateTime.of(2026, 12, 2, 5, 59));
            Leg bus = fixture.leg("BUS101", "CENTRAL", "MARKET", "2", 8,
                    LocalDateTime.of(2026, 12, 2, 5, 59));
            Leg expired = fixture.leg("RED", "AIRPORT", "TECHPARK", "6", 12, NEXT_DAY_EDGE);
            Assert.assertTrue(fixture.service.covers(passenger, metro), "metro covered");
            Assert.assertTrue(fixture.service.covers(passenger, bus), "bus covered");
            Assert.assertTrue(!fixture.service.covers(passenger, expired), "coverage ends at validTo");
        });

        TestRunner.check("MONTHLY_METRO covers only metro, and the best pass wins per leg", () -> {
            PassFixture fixture = new PassFixture();
            Passenger passenger = walletPassenger("P-MIXED", "2000.00");
            fixture.service.purchase(passenger, PassType.DAY);
            fixture.service.purchase(passenger, PassType.MONTHLY_METRO);
            LocalDateTime morning = LocalDateTime.of(2026, 12, 2, 5, 59);
            Leg metro = fixture.leg("RED", "AIRPORT", "TECHPARK", "6", 12, morning);
            Leg bus = fixture.leg("BUS101", "CENTRAL", "MARKET", "2", 8, morning);
            Leg tram = fixture.leg("TRAM1", "OLDTOWN", "MARKET", "3", 9, morning);

            Assert.assertTrue(fixture.service.covers(passenger, metro), "metro covered");
            Optional<TravelPass> metroBest = fixture.service.bestPassFor(passenger, metro);
            Assert.assertEquals(PassType.MONTHLY_METRO, metroBest.orElseThrow().getType(), "metro best pass");
            Optional<TravelPass> busBest = fixture.service.bestPassFor(passenger, bus);
            Assert.assertEquals(PassType.DAY, busBest.orElseThrow().getType(), "bus best pass");
            Optional<TravelPass> tramBest = fixture.service.bestPassFor(passenger, tram);
            Assert.assertEquals(PassType.DAY, tramBest.orElseThrow().getType(), "tram best pass is DAY");
        });

        TestRunner.check("requireValid checks ownership and the validity window", () -> {
            PassFixture fixture = new PassFixture();
            Passenger passenger = walletPassenger("P-VALID", "500.00");
            TravelPass day = fixture.service.purchase(passenger, PassType.DAY);

            fixture.clock.set(LocalDateTime.of(2026, 12, 2, 5, 59));
            Assert.assertEquals(day.getId(),
                    fixture.service.requireValid(day.getId(), "P-VALID", fixture.clock.localNow()).getId(),
                    "valid before the boundary");
            fixture.clock.set(NEXT_DAY_EDGE);
            Assert.assertThrows(PassExpiredException.class,
                    () -> fixture.service.requireValid(day.getId(), "P-VALID", fixture.clock.localNow()),
                    "expired at validTo");
            Assert.assertThrows(ValidationException.class,
                    () -> fixture.service.requireValid(day.getId(), "P-OTHER", fixture.clock.localNow()),
                    "another passenger");
            Assert.assertThrows(ValidationException.class,
                    () -> fixture.service.requireValid("PASS-999999", "P-VALID", fixture.clock.localNow()),
                    "unknown pass");
        });
    }
}
