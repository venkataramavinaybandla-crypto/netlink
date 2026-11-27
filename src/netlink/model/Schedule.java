// Role: Generates the departure times of one route from its first/last time and frequency.
// Inputs: routeId, first and last LocalTime, frequency in minutes (positive).
// Output: Immutable, ordered List of LocalTime departures plus departureCount().
// Threats: Zero/negative frequency looping forever, last before first, overflow near midnight, off-by-one at last.
// Stack: java.time.LocalTime, java.util.List, java.util.ArrayList, java.util.Collections, netlink.exception.ValidationException
package netlink.model;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import netlink.exception.ValidationException;

public final class Schedule {

    private static final int MAX_DEPARTURES = 10_000;

    private final String routeId;
    private final LocalTime firstDeparture;
    private final LocalTime lastDeparture;
    private final int frequencyMinutes;
    private final List<LocalTime> departures;

    public Schedule(String routeId, LocalTime firstDeparture, LocalTime lastDeparture, int frequencyMinutes)
            throws ValidationException {
        this.routeId = Validation.requireText(routeId, "schedule routeId");
        this.firstDeparture = Validation.requireNonNull(firstDeparture, "schedule first departure");
        this.lastDeparture = Validation.requireNonNull(lastDeparture, "schedule last departure");
        this.frequencyMinutes = Validation.requirePositive(frequencyMinutes, "schedule frequency minutes");
        if (lastDeparture.isBefore(firstDeparture)) {
            throw new ValidationException("schedule last departure " + lastDeparture
                    + " is before first departure " + firstDeparture);
        }
        this.departures = Collections.unmodifiableList(generate());
    }

    private List<LocalTime> generate() throws ValidationException {
        List<LocalTime> times = new ArrayList<>();
        LocalTime current = firstDeparture;
        while (!current.isAfter(lastDeparture)) {
            if (times.size() >= MAX_DEPARTURES) {
                throw new ValidationException("schedule for route " + routeId + " exceeds "
                        + MAX_DEPARTURES + " departures");
            }
            times.add(current);
            current = current.plusMinutes(frequencyMinutes);
        }
        return times;
    }

    public String getRouteId() {
        return routeId;
    }

    public LocalTime getFirstDeparture() {
        return firstDeparture;
    }

    public LocalTime getLastDeparture() {
        return lastDeparture;
    }

    public int getFrequencyMinutes() {
        return frequencyMinutes;
    }

    public List<LocalTime> getDepartures() {
        return departures;
    }

    public int departureCount() {
        return departures.size();
    }

    @Override
    public String toString() {
        return "Schedule[" + routeId + ", " + firstDeparture + "-" + lastDeparture
                + " every " + frequencyMinutes + " min, " + departures.size() + " departures]";
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Schedule)) {
            return false;
        }
        Schedule that = (Schedule) other;
        return frequencyMinutes == that.frequencyMinutes
                && routeId.equals(that.routeId)
                && firstDeparture.equals(that.firstDeparture)
                && lastDeparture.equals(that.lastDeparture);
    }

    @Override
    public int hashCode() {
        return Objects.hash(routeId, firstDeparture, lastDeparture, frequencyMinutes);
    }
}
