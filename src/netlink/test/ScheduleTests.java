// Role: Verifies Schedule generates the correct number of departures and rejects bad inputs.
// Inputs: First/last LocalTime and frequency values covering 06:00-22:00 seed windows.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Off-by-one at the last departure, zero frequency looping, missing input validation.
// Stack: java.time.LocalTime, netlink.exception.ValidationException, netlink.model.Schedule, netlink.test.Assert, netlink.test.TestRunner
package netlink.test;

import java.time.LocalTime;

import netlink.exception.ValidationException;
import netlink.model.Schedule;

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
    }
}
