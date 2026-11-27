// Role: Verifies booking windows, pricing, journey validation, atomic multi-leg reserve and payment failure.
// Inputs: Seed routes and hand-built Legs, a MutableClock fixed at 2026-12-01T06:00, stub payments.
// Output: PASS/FAIL cases recorded in TestRunner, plus shared fixture helpers for CancellationTests.
// Threats: Numeral drift, seat leaks on failure, clock faked incorrectly, flaky thread assertions.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, java.util.concurrent.atomic.AtomicInteger, netlink.booking.BookingService, netlink.booking.PaymentPort, netlink.booking.PolicyFactory, netlink.booking.StubPaymentPort, netlink.exception.BookingWindowException, netlink.exception.PaymentFailedException, netlink.exception.SeatUnavailableException, netlink.exception.ValidationException, netlink.fare.FareCalculator, netlink.fare.FareStrategyFactory, netlink.model.Journey, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.Route, netlink.model.Stop, netlink.model.Ticket, netlink.model.TicketStatus, netlink.model.Vehicle, netlink.network.NetworkGraph, netlink.persistence.SeedData, netlink.repository.TicketRepository, netlink.service.InMemoryVehicleRegistry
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
import netlink.booking.PaymentPort;
import netlink.booking.PolicyFactory;
import netlink.booking.StubPaymentPort;
import netlink.exception.BookingWindowException;
import netlink.exception.PaymentFailedException;
import netlink.exception.SeatUnavailableException;
import netlink.exception.ValidationException;
import netlink.fare.FareCalculator;
import netlink.fare.FareStrategyFactory;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.Route;
import netlink.model.Stop;
import netlink.model.Ticket;
import netlink.model.TicketStatus;
import netlink.model.Vehicle;
import netlink.network.NetworkGraph;
import netlink.persistence.SeedData;
import netlink.repository.TicketRepository;
import netlink.service.InMemoryVehicleRegistry;

public final class BookingTests {

    static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);
    static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 12, 1, 12, 0);

    private BookingTests() {
    }

    /** Fresh clock, network, registry, payment stub, ticket store and service for one test case. */
    static final class Fixture {

        final MutableClock clock;
        final StubPaymentPort payment;
        final TicketRepository tickets;
        final InMemoryVehicleRegistry registry;
        final NetworkGraph graph;
        final BookingService service;

        Fixture() throws Exception {
            clock = new MutableClock(T0);
            payment = new StubPaymentPort();
            tickets = new TicketRepository();
            graph = SeedData.buildNetwork();
            registry = InMemoryVehicleRegistry.fromRoutes(new ArrayList<>(graph.getRoutes()));
            service = new BookingService(new FareCalculator(new FareStrategyFactory()), new PolicyFactory(),
                    registry, payment, tickets, clock);
        }

        Route route(String routeId) throws Exception {
            return graph.requireRoute(routeId);
        }

        Vehicle vehicle(String routeId) throws Exception {
            return registry.vehicleFor(route(routeId));
        }
    }

    static Leg leg(Route route, String fromStopId, String toStopId, String distanceKm, int minutes,
            LocalDateTime departure) throws Exception {
        Stop from = null;
        Stop to = null;
        for (Stop stop : route.getStops()) {
            if (stop.getId().equals(fromStopId)) {
                from = stop;
            }
            if (stop.getId().equals(toStopId)) {
                to = stop;
            }
        }
        if (from == null || to == null) {
            throw new IllegalStateException("route " + route.getId() + " does not serve both stops");
        }
        return new Leg(route, from, to, new BigDecimal(distanceKm), minutes, departure);
    }

    static Passenger passenger(String id, PassengerCategory category) throws Exception {
        return new Passenger(id, "Test " + category.name(), 30, category);
    }

    static Journey journey(Leg... legs) throws Exception {
        return new Journey(List.of(legs), 0);
    }

    static Ticket book(Fixture fixture, Leg... legs) throws Exception {
        return fixture.service.book(passenger("P-TICKET", PassengerCategory.ADULT), journey(legs));
    }

    static void assertMoney(String expected, BigDecimal actual) {
        BigDecimal wanted = new BigDecimal(expected);
        if (actual == null || wanted.compareTo(actual) != 0) {
            throw new AssertionError("money mismatch (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    public static void run() {
        TestRunner.check("Bus window allows exactly 7 advance days and rejects one minute more", () -> {
            Fixture fixture = new Fixture();
            LocalDateTime edge = T0.plusDays(7);
            Ticket ticket = fixture.service.book(passenger("P-W1", PassengerCategory.ADULT),
                    journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, edge)));
            Assert.assertEquals(TicketStatus.CONFIRMED, ticket.getStatus(), "booked at the window edge");
            Assert.assertThrows(BookingWindowException.class,
                    () -> fixture.service.book(passenger("P-W2", PassengerCategory.ADULT),
                            journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8,
                                    edge.plusMinutes(1)))),
                    "bus beyond 7 days");
        });

        TestRunner.check("Metro window is 1 day; Tram window is 2 days", () -> {
            Fixture fixture = new Fixture();
            LocalDateTime metroEdge = T0.plusDays(1);
            Ticket metro = fixture.service.book(passenger("P-M1", PassengerCategory.ADULT),
                    journey(leg(fixture.route("RED"), "AIRPORT", "TECHPARK", "6", 12, metroEdge)));
            Assert.assertEquals(TicketStatus.CONFIRMED, metro.getStatus(), "metro at 1 day");
            Assert.assertThrows(BookingWindowException.class,
                    () -> fixture.service.book(passenger("P-M2", PassengerCategory.ADULT),
                            journey(leg(fixture.route("RED"), "AIRPORT", "TECHPARK", "6", 12,
                                    metroEdge.plusMinutes(1)))),
                    "metro beyond 1 day");

            LocalDateTime tramEdge = T0.plusDays(2);
            Ticket tram = fixture.service.book(passenger("P-T1", PassengerCategory.ADULT),
                    journey(leg(fixture.route("TRAM1"), "OLDTOWN", "MARKET", "3", 9, tramEdge)));
            Assert.assertEquals(TicketStatus.CONFIRMED, tram.getStatus(), "tram at 2 days");
            Assert.assertThrows(BookingWindowException.class,
                    () -> fixture.service.book(passenger("P-T2", PassengerCategory.ADULT),
                            journey(leg(fixture.route("TRAM1"), "OLDTOWN", "MARKET", "3", 9,
                                    tramEdge.plusMinutes(1)))),
                    "tram beyond 2 days");
        });

        TestRunner.check("Departure at or before now is rejected", () -> {
            Fixture fixture = new Fixture();
            Assert.assertThrows(BookingWindowException.class,
                    () -> book(fixture, leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, T0)),
                    "departing exactly now");
            Assert.assertThrows(BookingWindowException.class,
                    () -> book(fixture, leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8,
                            T0.minusMinutes(5))),
                    "past departure");
        });

        TestRunner.check("Booked totals: bus 2 km 10.00, metro 6 km 27.00, tram 3 km 15.00", () -> {
            Fixture fixture = new Fixture();
            Ticket bus = book(fixture,
                    leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE));
            assertMoney("10.00", bus.getTotalPaid());
            assertMoney("10.00", bus.getPaidFares().get(0));

            Ticket metro = book(fixture,
                    leg(fixture.route("RED"), "AIRPORT", "TECHPARK", "6", 12, DEPARTURE));
            assertMoney("27.00", metro.getTotalPaid());

            Ticket tram = book(fixture,
                    leg(fixture.route("TRAM1"), "OLDTOWN", "MARKET", "3", 9, DEPARTURE));
            assertMoney("15.00", tram.getTotalPaid());
        });

        TestRunner.check("Student pays 7.50 for the 2 km bus leg", () -> {
            Fixture fixture = new Fixture();
            Ticket ticket = fixture.service.book(passenger("P-STUDENT", PassengerCategory.STUDENT),
                    journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE)));
            assertMoney("7.50", ticket.getTotalPaid());
        });

        TestRunner.check("Invalid journeys and null inputs throw ValidationException", () -> {
            Fixture fixture = new Fixture();
            Leg metroLeg = leg(fixture.route("RED"), "AIRPORT", "CENTRAL", "10", 20, DEPARTURE);
            Leg disconnected = leg(fixture.route("BUS101"), "MARKET", "LAKESIDE", "3", 8,
                    DEPARTURE.plusMinutes(20));
            Assert.assertThrows(ValidationException.class,
                    () -> book(fixture, metroLeg, disconnected), "discontinuous legs");
            Assert.assertThrows(ValidationException.class,
                    () -> book(fixture,
                            leg(fixture.route("RED"), "AIRPORT", "CENTRAL", "10", 20,
                                    DEPARTURE.plusMinutes(40)),
                            leg(fixture.route("BLUE"), "CENTRAL", "STADIUM", "9", 18, DEPARTURE)),
                    "out-of-order legs");
            Assert.assertThrows(ValidationException.class, () -> new Journey(List.of(), 0), "empty journey");
            Assert.assertThrows(ValidationException.class, () -> fixture.service.book(null, journey(metroLeg)),
                    "null passenger");
            Assert.assertThrows(ValidationException.class,
                    () -> fixture.service.book(passenger("P-NULL", PassengerCategory.ADULT), null),
                    "null journey");
        });

        TestRunner.check("Full bus: 40 book, the 41st is rejected, one cancel frees a seat", () -> {
            Fixture fixture = new Fixture();
            for (int index = 0; index < 40; index++) {
                fixture.service.book(passenger("P-" + index, PassengerCategory.ADULT),
                        journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE)));
            }
            Assert.assertThrows(SeatUnavailableException.class,
                    () -> fixture.service.book(passenger("P-40", PassengerCategory.ADULT),
                            journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE))),
                    "41st passenger");
            Assert.assertEquals(40, fixture.payment.chargeCount(), "charge count");
            Assert.assertEquals(40, fixture.tickets.findAll().size(), "tickets saved");
            Assert.assertEquals(0, fixture.vehicle("BUS101").availableCount(DEPARTURE), "availability");

            Ticket first = fixture.tickets.findAll().get(0);
            fixture.clock.set(LocalDateTime.of(2026, 12, 1, 10, 0));
            Ticket cancelled = fixture.service.cancel(first.getId(), first.getPassengerId());
            Assert.assertEquals(TicketStatus.CANCELLED, cancelled.getStatus(), "cancelled");
            Assert.assertEquals(1, fixture.vehicle("BUS101").availableCount(DEPARTURE), "seat freed");
            fixture.clock.set(T0);
            Ticket rebooked = fixture.service.book(passenger("P-NEW", PassengerCategory.ADULT),
                    journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE)));
            Assert.assertEquals(TicketStatus.CONFIRMED, rebooked.getStatus(), "rebooked after cancel");
            Assert.assertEquals(0, fixture.vehicle("BUS101").availableCount(DEPARTURE), "bus full again");
        });

        TestRunner.check("Multi-leg booking is atomic: a full second leg releases the first", () -> {
            Fixture fixture = new Fixture();
            Vehicle red = fixture.vehicle("RED");
            Vehicle blue = fixture.vehicle("BLUE");
            LocalDateTime blueDeparture = LocalDateTime.of(2026, 12, 1, 12, 40);
            int redBefore = red.availableCount(DEPARTURE);
            for (int seat = 0; seat < 300; seat++) {
                blue.reserve(blueDeparture, null);
            }
            Assert.assertEquals(0, blue.availableCount(blueDeparture), "blue line filled");
            Assert.assertThrows(SeatUnavailableException.class,
                    () -> book(fixture,
                            leg(fixture.route("RED"), "AIRPORT", "CENTRAL", "10", 20, DEPARTURE),
                            leg(fixture.route("BLUE"), "CENTRAL", "STADIUM", "9", 18, blueDeparture)),
                    "second leg full");
            Assert.assertEquals(redBefore, red.availableCount(DEPARTURE), "red capacity restored");
            Assert.assertEquals(0, fixture.payment.chargeCount(), "nothing charged");
            Assert.assertEquals(0, fixture.tickets.findAll().size(), "no ticket saved");
        });

        TestRunner.check("Payment failure releases every seat and saves no ticket", () -> {
            Fixture fixture = new Fixture();
            PaymentPort failing = new PaymentPort() {
                @Override
                public String charge(Passenger passenger, BigDecimal amount) throws PaymentFailedException {
                    throw new PaymentFailedException("declined by test");
                }

                @Override
                public String refund(String paymentReference, BigDecimal amount) {
                    return paymentReference;
                }
            };
            BookingService service = new BookingService(new FareCalculator(new FareStrategyFactory()),
                    new PolicyFactory(), fixture.registry, failing, fixture.tickets, fixture.clock);
            Assert.assertThrows(PaymentFailedException.class,
                    () -> service.book(passenger("P-FAIL", PassengerCategory.ADULT),
                            journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE))),
                    "declined charge");
            Assert.assertEquals(40, fixture.vehicle("BUS101").availableCount(DEPARTURE), "seat released");
            Assert.assertEquals(0, fixture.tickets.findAll().size(), "no ticket saved");
        });

        TestRunner.check("Child fare 0.00 books with NO-CHARGE and no payment call", () -> {
            Fixture fixture = new Fixture();
            Ticket ticket = fixture.service.book(passenger("P-CHILD", PassengerCategory.CHILD),
                    journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8, DEPARTURE)));
            assertMoney("0.00", ticket.getTotalPaid());
            Assert.assertEquals("NO-CHARGE", ticket.getPaymentReference(), "free ride reference");
            Assert.assertEquals(0, fixture.payment.chargeCount(), "no charge call");
            Assert.assertEquals(1, fixture.tickets.findAll().size(), "ticket saved");
        });

        TestRunner.check("50 threads booking a 40-seat bus sell exactly 40 seats", () -> {
            Fixture fixture = new Fixture();
            int threads = 50;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch gate = new CountDownLatch(1);
            AtomicInteger sold = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();
            List<Future<?>> futures = new ArrayList<>();
            try {
                for (int index = 0; index < threads; index++) {
                    final int passengerNumber = index;
                    futures.add(pool.submit(() -> {
                        gate.await(5, TimeUnit.SECONDS);
                        try {
                            fixture.service.book(passenger("P-" + passengerNumber, PassengerCategory.ADULT),
                                    journey(leg(fixture.route("BUS101"), "CENTRAL", "MARKET", "2", 8,
                                            DEPARTURE)));
                            sold.incrementAndGet();
                        } catch (SeatUnavailableException expected) {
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
            Assert.assertEquals(40, sold.get(), "successful bookings");
            Assert.assertEquals(10, rejected.get(), "rejected bookings");
            Assert.assertEquals(40, fixture.payment.chargeCount(), "charge count");
            Assert.assertEquals(0, fixture.vehicle("BUS101").availableCount(DEPARTURE), "availability");
        });
    }
}
