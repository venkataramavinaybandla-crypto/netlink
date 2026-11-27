// Role: Verifies Schedule departure generation and ScheduleService stop-level next departures.
// Inputs: First/last LocalTime and frequency values plus the seed network's routes and stops.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Off-by-one at the last departure, zero frequency looping, wrong stop offset, midnight wrap.
// Stack: java.time.LocalDate, java.time.LocalTime, netlink.exception.ValidationException, netlink.model.Route, netlink.model.Schedule, netlink.model.Stop, netlink.network.NetworkGraph, netlink.persistence.SeedData, netlink.service.ScheduleService, netlink.test.Assert, netlink.test.TestRunner
package netlink.test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import netlink.exception.ValidationException;
import netlink.model.Route;
import netlink.model.Schedule;
import netlink.model.Stop;
import netlink.network.NetworkGraph;
import netlink.persistence.SeedData;
import netlink.service.ScheduleService;

public final class ScheduleTests {

    private static final LocalTime FIRST = LocalTime.of(6, 0);
    private static final LocalTime LAST = LocalTime.of(22, 0);

    private ScheduleTests() {
    }

    public static void run() {
        TestRunner.check("Bus/Tram schedule 06:00-22:00 every 15 min yields 65 departures", () -> {
            Schedule schedule = new Schedule("R-BUS", FIRST, LAST, 15);
            Assert.assertEquals(65, schedule.departureCount(), "departure count");
            Assert.assertEquals(FIRST, schedule.getDepartures().get(0), "first departure");
            Assert.assertEquals(LAST, schedule.getDepartures().get(64), "last departure");
        });

        TestRunner.check("Metro schedule 06:00-22:00 every 10 min yields 97 departures", () -> {
            Schedule schedule = new Schedule("R-MET", FIRST, LAST, 10);
            Assert.assertEquals(97, schedule.departureCount(), "departure count");
        });

        TestRunner.check("Single departure when first equals last", () -> {
            Schedule schedule = new Schedule("R-ONE", FIRST, FIRST, 15);
            Assert.assertEquals(1, schedule.departureCount(), "departure count");
        });

        TestRunner.check("Schedule rejects zero/negative frequency and inverted window", () -> {
            Assert.assertThrows(ValidationException.class, () -> new Schedule("R-BAD", FIRST, LAST, 0),
                    "zero frequency");
            Assert.assertThrows(ValidationException.class, () -> new Schedule("R-BAD", FIRST, LAST, -5),
                    "negative frequency");
            Assert.assertThrows(ValidationException.class, () -> new Schedule("R-BAD", LAST, FIRST, 15),
                    "last before first");
        });

        TestRunner.check("Schedule rejects blank route id and null times", () -> {
            Assert.assertThrows(ValidationException.class, () -> new Schedule(" ", FIRST, LAST, 15), "blank id");
            Assert.assertThrows(ValidationException.class, () -> new Schedule("R-BAD", null, LAST, 15), "null first");
            Assert.assertThrows(ValidationException.class, () -> new Schedule("R-BAD", FIRST, null, 15), "null last");
        });

        TestRunner.check("ScheduleService applies each stop's offset travel minutes", () -> {
            NetworkGraph graph = SeedData.buildNetwork();
            ScheduleService scheduleService = new ScheduleService();
            LocalDate date = LocalDate.of(2026, 12, 1);

            Route red = graph.requireRoute("RED");
            Stop central = graph.requireStop("CENTRAL");
            Assert.assertEquals(List.of(LocalTime.of(6, 20), LocalTime.of(6, 30), LocalTime.of(6, 40)),
                    scheduleService.nextDepartures(red, central, date, LocalTime.of(6, 5), 3),
                    "metro from 06:05");
            Assert.assertEquals(LocalTime.of(6, 20),
                    scheduleService.nextDepartures(red, central, date, LocalTime.of(6, 20), 1).get(0),
                    "from time is inclusive");
            Assert.assertEquals(0,
                    scheduleService.nextDepartures(red, central, date, LocalTime.of(22, 21), 3).size(),
                    "service over");
            Assert.assertEquals(LocalTime.of(22, 20),
                    scheduleService.nextDepartures(red, central, date, LocalTime.of(22, 0), 100)
                            .get(scheduleService.nextDepartures(red, central, date, LocalTime.of(22, 0), 100)
                                    .size() - 1),
                    "last metro departure at Central");

            Route bus = graph.requireRoute("BUS101");
            Stop market = graph.requireStop("MARKET");
            Assert.assertEquals(List.of(LocalTime.of(6, 8), LocalTime.of(6, 23), LocalTime.of(6, 38)),
                    scheduleService.nextDepartures(bus, market, date, LocalTime.of(6, 0), 3),
                    "bus from 06:00");
        });
    }
}
