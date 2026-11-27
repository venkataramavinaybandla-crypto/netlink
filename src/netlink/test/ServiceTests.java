// Role: Verifies PassengerService validation/id rules and VehicleService availability and free seats.
// Inputs: Temp data directory, MutableClock at 2026-12-01T06:00, two Bus 101 bookings at 12:00.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Name/age rules drifting, duplicate ids, seat lists including taken seats, leftover temp dirs.
// Stack: java.math.BigDecimal, java.nio.file.Files, java.nio.file.Path, java.time.LocalDateTime, java.util.List, netlink.exception.ValidationException, netlink.model.Journey, netlink.model.PassengerCategory, netlink.model.Route, netlink.service.ServiceRegistry
package netlink.test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import netlink.exception.ValidationException;
import netlink.model.Journey;
import netlink.model.PassengerCategory;
import netlink.model.Route;
import netlink.service.ServiceRegistry;

public final class ServiceTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);
    private static final LocalDateTime D = LocalDateTime.of(2026, 12, 1, 12, 0);

    private ServiceTests() {
    }

    public static void run() {
        TestRunner.check("PassengerService registers P006 and validates names, ages and categories", () -> {
            Path directory = Files.createTempDirectory("netlink-service-");
            try {
                ServiceRegistry registry = ServiceRegistry.create(directory, new MutableClock(T0));
                Assert.assertEquals("P006",
                        registry.registerPassenger("Nisha", 31, PassengerCategory.ADULT).getId(),
                        "next id");
                String longName = "x".repeat(61);
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger(null, 30, PassengerCategory.ADULT), "null name");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger("   ", 30, PassengerCategory.ADULT), "blank name");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger(longName, 30, PassengerCategory.ADULT), "61 chars");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger("New\nLine", 30, PassengerCategory.ADULT), "newline");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger("Old", -1, PassengerCategory.ADULT), "-1 age");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger("Old", 121, PassengerCategory.ADULT), "121 age");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger("Big Kid", 5, PassengerCategory.CHILD),
                        "CHILD aged 5");
                Assert.assertThrows(ValidationException.class,
                        () -> registry.registerPassenger("Tiny Adult", 4, PassengerCategory.ADULT),
                        "ADULT aged 4");
                Assert.assertThrows(ValidationException.class, () -> registry.topUp("P999", BigDecimal.ONE),
                        "unknown passenger");
            } finally {
                PersistenceTests.deleteTree(directory);
            }
        });

        TestRunner.check("VehicleService reports 38 seats and excludes taken seat numbers", () -> {
            Path directory = Files.createTempDirectory("netlink-service-");
            try {
                ServiceRegistry registry = ServiceRegistry.create(directory, new MutableClock(T0));
                Route bus = registry.graph().requireRoute("BUS101");
                registry.book(registry.findPassenger("P001").orElseThrow(),
                        new Journey(List.of(PersistenceTests.leg(registry, "BUS101", "CENTRAL", "MARKET",
                                "2", 8, D)), 0));
                registry.book(registry.findPassenger("P003").orElseThrow(),
                        new Journey(List.of(PersistenceTests.leg(registry, "BUS101", "CENTRAL", "MARKET",
                                "2", 8, D)), 0));

                Assert.assertEquals(38, registry.vehicleService().availableCount(bus, D), "capacity");
                List<Integer> seats = registry.vehicleService().availableSeats(bus, D);
                Assert.assertEquals(38, seats.size(), "free seat list");
                Assert.assertTrue(!seats.contains(1) && !seats.contains(2), "taken seats excluded");
                Assert.assertTrue(seats.contains(3), "seat 3 is free");
            } finally {
                PersistenceTests.deleteTree(directory);
            }
        });
    }
}
