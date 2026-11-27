// Role: Tests vehicle reserve/release behaviour, full and taken-seat rejection, and input validation.
// Inputs: Bus, MetroTrain and Tram instances with controlled departures.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Tests that pass on wrong exception types, shared static state, departures in the past.
// Stack: java.time.LocalDateTime, java.util.ArrayList, java.util.List, netlink.booking.SeatAllocation, netlink.exception.SeatUnavailableException, netlink.exception.ValidationException, netlink.model.Bus, netlink.model.MetroTrain, netlink.model.Tram, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.test.Assert, netlink.test.TestRunner
package netlink.test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import netlink.booking.SeatAllocation;
import netlink.exception.SeatUnavailableException;
import netlink.exception.ValidationException;
import netlink.model.Bus;
import netlink.model.MetroTrain;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.Tram;

public final class VehicleTests {

    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 12, 1, 9, 0);

    private VehicleTests() {
    }

    public static void run() {
        TestRunner.check("Bus reserve assigns seat 1 and release frees it", () -> {
            Bus bus = new Bus("BUS-1");
            Assert.assertEquals(40, bus.availableCount(DEPARTURE), "new bus availability");
            SeatAllocation allocation = bus.reserve(DEPARTURE, null);
            Assert.assertEquals(Integer.valueOf(1), allocation.getSeatNumber(), "lowest free seat");
            Assert.assertEquals(39, bus.availableCount(DEPARTURE), "after reserve");
            bus.release(allocation);
            Assert.assertEquals(40, bus.availableCount(DEPARTURE), "after release");
        });

        TestRunner.check("MetroTrain reserves counted capacity and release restores it", () -> {
            MetroTrain train = new MetroTrain("MET-1");
            Assert.assertEquals(300, train.availableCount(DEPARTURE), "new train availability");
            SeatAllocation allocation = train.reserve(DEPARTURE, null);
            Assert.assertEquals(null, allocation.getSeatNumber(), "metro has no seat number");
            Assert.assertEquals(299, train.availableCount(DEPARTURE), "after reserve");
            train.release(allocation);
            Assert.assertEquals(300, train.availableCount(DEPARTURE), "after release");
        });

        TestRunner.check("Tram reserves seat 1 and release frees it", () -> {
            Tram tram = new Tram("TRAM-1");
            Assert.assertEquals(30, tram.availableCount(DEPARTURE), "new tram availability");
            SeatAllocation allocation = tram.reserve(DEPARTURE, null);
            Assert.assertEquals(Integer.valueOf(1), allocation.getSeatNumber(), "lowest free seat");
            Assert.assertEquals(29, tram.availableCount(DEPARTURE), "after reserve");
            tram.release(allocation);
            Assert.assertEquals(30, tram.availableCount(DEPARTURE), "after release");
        });

        TestRunner.check("Full bus rejects the 41st booking", () -> {
            Bus bus = new Bus("BUS-FULL");
            for (int i = 0; i < 40; i++) {
                bus.reserve(DEPARTURE, null);
            }
            Assert.assertEquals(0, bus.availableCount(DEPARTURE), "bus must be full");
            Assert.assertTrue(!bus.hasAvailability(DEPARTURE), "no availability when full");
            Assert.assertThrows(SeatUnavailableException.class, () -> bus.reserve(DEPARTURE, null),
                    "41st booking must be rejected");
        });

        TestRunner.check("Full metro rejects capacity above 300", () -> {
            MetroTrain train = new MetroTrain("MET-FULL");
            for (int i = 0; i < 300; i++) {
                train.reserve(DEPARTURE, null);
            }
            Assert.assertThrows(SeatUnavailableException.class, () -> train.reserve(DEPARTURE, null),
                    "301st booking must be rejected");
        });

        TestRunner.check("Taken seat rejects a second request for the same number", () -> {
            Bus bus = new Bus("BUS-TAKEN");
            bus.reserve(DEPARTURE, 7);
            Assert.assertThrows(SeatUnavailableException.class, () -> bus.reserve(DEPARTURE, 7),
                    "seat 7 is taken");
            bus.reserve(DEPARTURE, 8);
        });

        TestRunner.check("Seat number outside capacity is rejected", () -> {
            Tram tram = new Tram("TRAM-RANGE");
            Assert.assertThrows(ValidationException.class, () -> tram.reserve(DEPARTURE, 0), "seat 0 invalid");
            Assert.assertThrows(ValidationException.class, () -> tram.reserve(DEPARTURE, 31), "seat 31 invalid");
        });

        TestRunner.check("Double release is harmless", () -> {
            Bus bus = new Bus("BUS-DBL");
            SeatAllocation allocation = bus.reserve(DEPARTURE, 3);
            bus.release(allocation);
            bus.release(allocation);
            Assert.assertEquals(40, bus.availableCount(DEPARTURE), "availability must not exceed capacity");
        });

        TestRunner.check("Availability is tracked per departure", () -> {
            Bus bus = new Bus("BUS-DEP");
            LocalDateTime later = DEPARTURE.plusHours(1);
            bus.reserve(DEPARTURE, null);
            Assert.assertEquals(39, bus.availableCount(DEPARTURE), "first departure");
            Assert.assertEquals(40, bus.availableCount(later), "later departure untouched");
        });

        TestRunner.check("Reserve requires a departure", () -> {
            Bus bus = new Bus("BUS-NULL");
            Assert.assertThrows(NullPointerException.class, () -> bus.reserve(null, null), "null departure");
        });

        TestRunner.check("Constructor validation rejects bad vehicle input", () -> {
            Assert.assertThrows(ValidationException.class, () -> new Bus(""), "blank bus id");
            Assert.assertThrows(ValidationException.class, () -> new Bus(null), "null bus id");
            Assert.assertThrows(ValidationException.class, () -> new Bus("BUS-ZERO", 0), "zero capacity");
            Assert.assertThrows(ValidationException.class, () -> new Tram("TRAM-NEG", -5), "negative capacity");
            Assert.assertThrows(ValidationException.class, () -> new MetroTrain("MET-ZERO", 0), "zero capacity");
        });

        TestRunner.check("Passenger validation rejects blank id, null category, negative age", () -> {
            new Passenger("P1", "Asha", 20, PassengerCategory.ADULT);
            Assert.assertThrows(ValidationException.class,
                    () -> new Passenger("  ", "Asha", 20, PassengerCategory.ADULT), "blank passenger id");
            Assert.assertThrows(ValidationException.class,
                    () -> new Passenger("P1", null, 20, PassengerCategory.ADULT), "null name");
            Assert.assertThrows(ValidationException.class,
                    () -> new Passenger("P1", "Asha", -1, PassengerCategory.ADULT), "negative age");
            Assert.assertThrows(ValidationException.class, () -> new Passenger("P1", "Asha", 20, null),
                    "null category");
        });

        TestRunner.check("Seat allocations are unique across a full bus", () -> {
            Bus bus = new Bus("BUS-UNIQ");
            List<Integer> seats = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                seats.add(bus.reserve(DEPARTURE, null).getSeatNumber());
            }
            seats.sort(null);
            for (int i = 0; i < 40; i++) {
                Assert.assertEquals(i + 1, seats.get(i).intValue(), "seat numbering must be dense");
            }
        });
    }
}
