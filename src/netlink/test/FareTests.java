// Role: Verifies fare slabs, peak multipliers, category discounts, rounding, journeys, passes and cheapest ranking.
// Inputs: Hand-built Legs and Journeys with fixed 2026-12-01 departure times, plus the seed network.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Numeral drift versus context.md 5.1, double rounding, wrong peak edges, flaky thread assertions.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.time.LocalTime, java.util.ArrayList, java.util.List, java.util.concurrent.Callable, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, netlink.fare.CategoryDiscountDecorator, netlink.fare.FareBreakdown, netlink.fare.FareCalculator, netlink.fare.FareStrategy, netlink.fare.FareStrategyFactory, netlink.fare.PassCoverage, netlink.model.Journey, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.Route, netlink.model.Schedule, netlink.model.Segment, netlink.model.Stop, netlink.model.TransportMode, netlink.network.DistanceCostEstimator, netlink.network.RouteSearchService, netlink.network.SearchCriteria, netlink.persistence.SeedData, netlink.exception.ValidationException, netlink.test.Assert, netlink.test.TestRunner
package netlink.test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import netlink.exception.ValidationException;
import netlink.fare.CategoryDiscountDecorator;
import netlink.fare.FareBreakdown;
import netlink.fare.FareCalculator;
import netlink.fare.FareStrategy;
import netlink.fare.FareStrategyFactory;
import netlink.fare.PassCoverage;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.Route;
import netlink.model.Schedule;
import netlink.model.Segment;
import netlink.model.Stop;
import netlink.model.TransportMode;
import netlink.network.DistanceCostEstimator;
import netlink.network.RouteSearchService;
import netlink.network.SearchCriteria;
import netlink.persistence.SeedData;

public final class FareTests {

    private static final LocalDateTime NOON = at(12, 0);
    private static final LocalDateTime SERVICE_START = at(6, 0);

    private FareTests() {
    }

    private static LocalDateTime at(int hour, int minute) {
        return LocalDateTime.of(2026, 12, 1, hour, minute);
    }

    private static Route route(TransportMode mode) throws Exception {
        Stop from = new Stop("A", "Alpha");
        Stop to = new Stop("B", "Beta");
        String id = "R-" + mode.name();
        return new Route(id, "Test " + mode.getDisplayName(), mode, List.of(from, to),
                List.of(new Segment(from, to, BigDecimal.ONE, 10)),
                new Schedule(id, LocalTime.of(6, 0), LocalTime.of(22, 0), 15));
    }

    private static Leg leg(TransportMode mode, String distanceKm, LocalDateTime departure) throws Exception {
        Route route = route(mode);
        return new Leg(route, route.getStops().get(0), route.getStops().get(1),
                new BigDecimal(distanceKm), 10, departure);
    }

    private static Passenger passenger(PassengerCategory category) throws Exception {
        return new Passenger("P-" + category.name(), "Test " + category.name(), 30, category);
    }

    private static FareCalculator calculator() {
        return new FareCalculator(new FareStrategyFactory());
    }

    private static BigDecimal fare(TransportMode mode, String distanceKm, LocalDateTime departure,
            PassengerCategory category) throws Exception {
        return calculator().legFare(leg(mode, distanceKm, departure), passenger(category));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        BigDecimal wanted = new BigDecimal(expected);
        if (actual == null || wanted.compareTo(actual) != 0) {
            throw new AssertionError("money mismatch (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    public static void run() {
        TestRunner.check("Metro slabs at 12:00 price 9/18/18/27/27/36/36/45", () -> {
            assertMoney("9.00", fare(TransportMode.METRO, "2.00", NOON, PassengerCategory.ADULT));
            assertMoney("18.00", fare(TransportMode.METRO, "2.01", NOON, PassengerCategory.ADULT));
            assertMoney("18.00", fare(TransportMode.METRO, "5.00", NOON, PassengerCategory.ADULT));
            assertMoney("27.00", fare(TransportMode.METRO, "5.01", NOON, PassengerCategory.ADULT));
            assertMoney("27.00", fare(TransportMode.METRO, "12.00", NOON, PassengerCategory.ADULT));
            assertMoney("36.00", fare(TransportMode.METRO, "12.01", NOON, PassengerCategory.ADULT));
            assertMoney("36.00", fare(TransportMode.METRO, "21.00", NOON, PassengerCategory.ADULT));
            assertMoney("45.00", fare(TransportMode.METRO, "21.01", NOON, PassengerCategory.ADULT));
        });

        TestRunner.check("Metro 6 km at 08:30 keeps 30.00 (no off-peak discount in peak)", () -> {
            assertMoney("30.00", fare(TransportMode.METRO, "6", at(8, 30), PassengerCategory.ADULT));
        });

        TestRunner.check("Bus stage fare: 5 km 10.00, 5.01 km 12.00, 9 km 18.00", () -> {
            assertMoney("10.00", fare(TransportMode.BUS, "5.00", NOON, PassengerCategory.ADULT));
            assertMoney("12.00", fare(TransportMode.BUS, "5.01", NOON, PassengerCategory.ADULT));
            assertMoney("18.00", fare(TransportMode.BUS, "9", NOON, PassengerCategory.ADULT));
            assertMoney("21.60", fare(TransportMode.BUS, "9", at(8, 30), PassengerCategory.ADULT));
        });

        TestRunner.check("Tram flat 15.00 at noon, 18.00 in peak", () -> {
            assertMoney("15.00", fare(TransportMode.TRAM, "4", NOON, PassengerCategory.ADULT));
            assertMoney("18.00", fare(TransportMode.TRAM, "4", at(8, 30), PassengerCategory.ADULT));
        });

        TestRunner.check("Category concessions: bus 5 km student 7.50, senior 6.00, child 0.00", () -> {
            assertMoney("7.50", fare(TransportMode.BUS, "5", NOON, PassengerCategory.STUDENT));
            assertMoney("6.00", fare(TransportMode.BUS, "5", NOON, PassengerCategory.SENIOR));
            assertMoney("0.00", fare(TransportMode.BUS, "5", NOON, PassengerCategory.CHILD));
            assertMoney("10.80", fare(TransportMode.TRAM, "4", at(8, 30), PassengerCategory.SENIOR));
            assertMoney("13.50", fare(TransportMode.METRO, "3", NOON, PassengerCategory.STUDENT));
        });

        TestRunner.check("Peak boundaries on bus 5 km: 08:00 and 17:00 in, 10:00 and 20:00 out", () -> {
            assertMoney("10.00", fare(TransportMode.BUS, "5", at(7, 59), PassengerCategory.ADULT));
            assertMoney("12.00", fare(TransportMode.BUS, "5", at(8, 0), PassengerCategory.ADULT));
            assertMoney("12.00", fare(TransportMode.BUS, "5", at(9, 59), PassengerCategory.ADULT));
            assertMoney("10.00", fare(TransportMode.BUS, "5", at(10, 0), PassengerCategory.ADULT));
            assertMoney("10.00", fare(TransportMode.BUS, "5", at(16, 59), PassengerCategory.ADULT));
            assertMoney("12.00", fare(TransportMode.BUS, "5", at(17, 0), PassengerCategory.ADULT));
            assertMoney("12.00", fare(TransportMode.BUS, "5", at(19, 59), PassengerCategory.ADULT));
            assertMoney("10.00", fare(TransportMode.BUS, "5", at(20, 0), PassengerCategory.ADULT));
        });

        TestRunner.check("Rounding happens once: 10.05 less 25% is 7.5375 raw, 7.54 rounded", () -> {
            FareStrategy stub = ignored -> new BigDecimal("10.05");
            Leg leg = leg(TransportMode.METRO, "5", NOON);
            FareStrategy discounted = new CategoryDiscountDecorator(stub, PassengerCategory.STUDENT);
            BigDecimal raw = discounted.fare(leg);
            assertMoney("7.5375", raw);
            assertMoney("7.54", FareCalculator.round(raw));
        });

        TestRunner.check("Two-leg metro journey: 54.00 adult, 40.50 student, 60.00 peak, 57.00 mixed, 0 child",
                () -> {
                    Journey noon = new Journey(List.of(
                            leg(TransportMode.METRO, "10", NOON),
                            leg(TransportMode.METRO, "9", NOON.plusMinutes(30))), 0);
                    FareBreakdown adult = calculator().fare(noon, passenger(PassengerCategory.ADULT));
                    assertMoney("27.00", adult.legFare(0));
                    assertMoney("27.00", adult.legFare(1));
                    assertMoney("54.00", adult.total());
                    assertMoney("54.00", adult.legFare(0).add(adult.legFare(1)));
                    Assert.assertEquals(2, adult.legCount(), "one fare entry per leg");
                    assertMoney("40.50",
                            calculator().fare(noon, passenger(PassengerCategory.STUDENT)).total());

                    Journey peak = new Journey(List.of(
                            leg(TransportMode.METRO, "10", at(8, 30)),
                            leg(TransportMode.METRO, "9", at(8, 40))), 0);
                    assertMoney("60.00", calculator().fare(peak, passenger(PassengerCategory.ADULT)).total());

                    Journey mixed = new Journey(List.of(
                            leg(TransportMode.METRO, "10", at(7, 55)),
                            leg(TransportMode.METRO, "9", at(8, 5))), 0);
                    FareBreakdown mixedBreakdown =
                            calculator().fare(mixed, passenger(PassengerCategory.ADULT));
                    assertMoney("27.00", mixedBreakdown.legFare(0));
                    assertMoney("30.00", mixedBreakdown.legFare(1));
                    assertMoney("57.00", mixedBreakdown.total());

                    assertMoney("0.00",
                            calculator().fare(noon, passenger(PassengerCategory.CHILD)).total());
                });

        TestRunner.check("Pass coverage zeroes metro legs while the bus leg is still charged", () -> {
            PassCoverage metroOnly = (passenger, leg) -> leg.getMode() == TransportMode.METRO;
            FareCalculator coveredCalculator =
                    new FareCalculator(new FareStrategyFactory(), metroOnly);
            Passenger adult = passenger(PassengerCategory.ADULT);
            Journey mixed = new Journey(List.of(
                    leg(TransportMode.METRO, "6", NOON),
                    leg(TransportMode.BUS, "3", NOON.plusMinutes(30))), 0);
            FareBreakdown breakdown = coveredCalculator.fare(mixed, adult);
            Assert.assertTrue(breakdown.isCovered(0), "metro leg is pass covered");
            Assert.assertTrue(!breakdown.isCovered(1), "bus leg is not covered");
            assertMoney("0.00", breakdown.legFare(0));
            assertMoney("10.00", breakdown.legFare(1));
            assertMoney("10.00", breakdown.total());
        });

        TestRunner.check("Invalid inputs throw ValidationException", () -> {
            Passenger adult = passenger(PassengerCategory.ADULT);
            Leg valid = leg(TransportMode.BUS, "3", NOON);
            Assert.assertThrows(ValidationException.class,
                    () -> calculator().legFare((Leg) null, adult), "null leg");
            Assert.assertThrows(ValidationException.class,
                    () -> calculator().legFare(valid, (Passenger) null), "null passenger");
            Route metro = route(TransportMode.METRO);
            Assert.assertThrows(ValidationException.class,
                    () -> new Leg(metro, metro.getStops().get(0), metro.getStops().get(1),
                            new BigDecimal("0.00"), 10, NOON),
                    "zero-distance leg cannot even be built");
            Assert.assertThrows(ValidationException.class,
                    () -> new FareStrategyFactory(false).forMode(TransportMode.BUS, PassengerCategory.ADULT),
                    "unregistered mode");
            Assert.assertThrows(ValidationException.class,
                    () -> calculator().fare(null, adult), "null journey");
        });

        TestRunner.check("Fresh factory with TRAM overridden to flat 20 prices tram at 20.00", () -> {
            FareStrategyFactory factory = new FareStrategyFactory();
            FareStrategy flatTwenty = ignored -> new BigDecimal("20.00");
            factory.register(TransportMode.TRAM, () -> flatTwenty);
            BigDecimal priced = new FareCalculator(factory)
                    .legFare(leg(TransportMode.TRAM, "4", NOON), passenger(PassengerCategory.ADULT));
            assertMoney("20.00", priced);
        });

        TestRunner.check("50 threads pricing the same leg all get 30.00", () -> {
            Leg shared = leg(TransportMode.METRO, "12.01", at(8, 15));
            Passenger student = passenger(PassengerCategory.STUDENT);
            FareCalculator sharedCalculator = calculator();
            int threads = 50;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch gate = new CountDownLatch(1);
            try {
                List<Future<BigDecimal>> results = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                    Callable<BigDecimal> task = () -> {
                        gate.await(5, TimeUnit.SECONDS);
                        return sharedCalculator.legFare(shared, student);
                    };
                    results.add(pool.submit(task));
                }
                gate.countDown();
                BigDecimal expected = new BigDecimal("30.00");
                for (Future<BigDecimal> result : results) {
                    assertMoney(expected.toPlainString(), result.get(10, TimeUnit.SECONDS));
                }
            } finally {
                pool.shutdownNow();
            }
        });

        TestRunner.check("CHEAPEST exact fare never exceeds FASTEST on seed data", () -> {
            RouteSearchService service =
                    new RouteSearchService(SeedData.buildNetwork(), new DistanceCostEstimator());
            FareCalculator fareCalculator = calculator();
            Passenger adult = passenger(PassengerCategory.ADULT);
            LocalDateTime departure = at(9, 0);
            String[][] pairs = {
                {"AIRPORT", "STADIUM"}, {"GREENFIELD", "HARBOR"}, {"UNIVERSITY", "HILLCREST"}
            };
            for (String[] pair : pairs) {
                BigDecimal cheapest = fareCalculator.fare(
                        service.search(pair[0], pair[1], SearchCriteria.CHEAPEST, departure).get(0),
                        adult).total();
                BigDecimal fastest = fareCalculator.fare(
                        service.search(pair[0], pair[1], SearchCriteria.FASTEST, departure).get(0),
                        adult).total();
                Assert.assertTrue(cheapest.compareTo(fastest) <= 0,
                        pair[0] + " -> " + pair[1] + ": cheapest " + cheapest
                                + " exceeds fastest " + fastest);
            }
        });
    }
}
