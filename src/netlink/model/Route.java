// Role: An ordered stop list plus adjacent segments served by one mode, with its schedule.
// Inputs: id, name, TransportMode, ordered stops, segments between adjacent stops, Schedule.
// Output: Immutable route validating that segments match the stop order.
// Threats: Stops/segments out of sync or non-adjacent, fewer than two stops, null schedule, mode mismatch.
// Stack: java.util.List, java.util.ArrayList, java.util.Collections, netlink.exception.ValidationException, netlink.exception.InvalidRouteException, netlink.model.contract.Identifiable
package netlink.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;

public final class Route implements Identifiable {

    private final String id;
    private final String name;
    private final TransportMode mode;
    private final List<Stop> stops;
    private final List<Segment> segments;
    private final Schedule schedule;

    public Route(String id, String name, TransportMode mode, List<Stop> stops, List<Segment> segments,
            Schedule schedule) throws ValidationException, InvalidRouteException {
        this.id = Validation.requireText(id, "route id");
        this.name = Validation.requireText(name, "route name");
        this.mode = Validation.requireNonNull(mode, "route mode");
        this.schedule = Validation.requireNonNull(schedule, "route schedule");
        if (stops == null || stops.size() < 2) {
            throw new ValidationException("route " + id + " needs at least 2 stops");
        }
        this.stops = Collections.unmodifiableList(new ArrayList<>(stops));
        if (segments == null) {
            throw new ValidationException("route " + id + " segments must not be null");
        }
        this.segments = Collections.unmodifiableList(new ArrayList<>(segments));
        if (this.segments.size() != this.stops.size() - 1) {
            throw new InvalidRouteException("route " + id + " has " + this.stops.size() + " stops but "
                    + this.segments.size() + " segments");
        }
        for (int i = 0; i < this.segments.size(); i++) {
            Segment segment = this.segments.get(i);
            if (!segment.getFrom().equals(this.stops.get(i)) || !segment.getTo().equals(this.stops.get(i + 1))) {
                throw new InvalidRouteException("route " + id + " segment " + i + " (" + segment
                        + ") does not join stops " + this.stops.get(i) + " -> " + this.stops.get(i + 1));
            }
        }
    }

    @Override
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public TransportMode getMode() {
        return mode;
    }

    public List<Stop> getStops() {
        return stops;
    }

    public List<Segment> getSegments() {
        return segments;
    }

    public Schedule getSchedule() {
        return schedule;
    }

    @Override
    public String toString() {
        return name + " [" + mode.getDisplayName() + ", " + stops.size() + " stops]";
    }
}
