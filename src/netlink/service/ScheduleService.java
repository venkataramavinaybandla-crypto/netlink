// Role: Computes the next departures at a specific stop, using the route's offset travel time.
// Inputs: Route, Stop, LocalDate, a from LocalTime and how many departures to return.
// Output: Up to count LocalTimes on that date at or after from; empty when the service day is over.
// Threats: Offset drift versus JourneyPlanner, wrapping past midnight, off-by-one at the from time.
// Stack: java.time.LocalDate, java.time.LocalTime, java.util.ArrayList, java.util.List, netlink.model.Route, netlink.model.Schedule, netlink.model.Stop, netlink.network.JourneyPlanner, netlink.exception.InvalidRouteException, netlink.exception.ValidationException
package netlink.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.model.Route;
import netlink.model.Schedule;
import netlink.model.Stop;
import netlink.network.JourneyPlanner;

public final class ScheduleService {

    private static final int MINUTES_PER_DAY = 24 * 60;

    /** Departures at {@code stop} on {@code date}, at or after {@code from}, at most {@code count}. */
    public List<LocalTime> nextDepartures(Route route, Stop stop, LocalDate date, LocalTime from,
            int count) throws InvalidRouteException, ValidationException {
        if (route == null || stop == null || date == null || from == null) {
            throw new ValidationException("departures need a route, stop, date and time");
        }
        if (count <= 0) {
            return List.of();
        }
        Schedule schedule = route.getSchedule();
        int offset = JourneyPlanner.offsetMinutes(route, stop);
        int firstMinute = schedule.getFirstDeparture().getHour() * 60
                + schedule.getFirstDeparture().getMinute();
        int lastMinute = schedule.getLastDeparture().getHour() * 60
                + schedule.getLastDeparture().getMinute();
        int frequency = schedule.getFrequencyMinutes();

        List<LocalTime> departures = new ArrayList<>();
        for (int minute = firstMinute + offset; minute <= lastMinute + offset;
                minute += frequency) {
            if (minute >= MINUTES_PER_DAY) {
                break;
            }
            LocalTime departure = LocalTime.of(minute / 60, minute % 60);
            if (departure.isBefore(from)) {
                continue;
            }
            departures.add(departure);
            if (departures.size() == count) {
                break;
            }
        }
        return List.copyOf(departures);
    }
}
