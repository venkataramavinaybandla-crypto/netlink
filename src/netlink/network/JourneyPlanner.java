// Role: Converts a path of graph edges into a Journey, attaching real scheduled departures and waiting time.
// Inputs: Ordered Edge list from the search, the earliest acceptable departure, and the graph's routes/schedules.
// Output: A Journey whose legs board at the next scheduled departure at or after arrival, with waiting minutes.
// Threats: Broken stop continuity, infinite schedule stepping at end of service, midnight wrap, negative waits.
// Stack: java.math.BigDecimal, java.time.Duration, java.time.LocalDateTime, java.time.LocalTime, java.util.ArrayList, java.util.List, java.util.Objects, netlink.model.Leg, netlink.model.Journey, netlink.model.Route, netlink.model.Stop, netlink.model.Segment, netlink.exception.ValidationException, netlink.exception.InvalidRouteException
package netlink.network;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Route;
import netlink.model.Segment;
import netlink.model.Stop;

public final class JourneyPlanner {

    private static final int MAX_SERVICE_ROLL_DAYS = 3;

    private final NetworkGraph graph;

    public JourneyPlanner(NetworkGraph graph) {
        this.graph = Objects.requireNonNull(graph, "graph");
    }

    public Journey plan(List<NetworkGraph.Edge> edges, LocalDateTime departureFrom)
            throws ValidationException, InvalidRouteException {
        if (edges == null || edges.isEmpty()) {
            throw new ValidationException("a journey needs at least one edge");
        }
        if (departureFrom == null) {
            throw new ValidationException("journey departure time must not be null");
        }

        List<Leg> legs = new ArrayList<>();
        int waitingMinutes = 0;
        LocalDateTime readyAt = departureFrom;
        int index = 0;
        Stop lastAlighted = null;

        while (index < edges.size()) {
            NetworkGraph.Edge first = edges.get(index);
            if (lastAlighted != null && !first.getFrom().equals(lastAlighted)) {
                throw new InvalidRouteException("path is not continuous at stop " + lastAlighted.getId());
            }
            Route route = first.getRoute();
            Stop boarding = first.getFrom();
            Stop alighting = boarding;
            BigDecimal distance = BigDecimal.ZERO;
            int minutes = 0;

            while (index < edges.size() && edges.get(index).getRoute().getId().equals(route.getId())) {
                NetworkGraph.Edge edge = edges.get(index);
                if (!edge.getFrom().equals(alighting)) {
                    throw new InvalidRouteException("path is not continuous at stop " + alighting.getId());
                }
                distance = distance.add(edge.getDistanceKm());
                minutes += edge.getTravelMinutes();
                alighting = edge.getTo();
                index++;
            }

            lastAlighted = alighting;
            LocalDateTime departure = nextDeparture(route, boarding, readyAt);
            waitingMinutes += (int) Duration.between(readyAt, departure).toMinutes();
            legs.add(new Leg(route, boarding, alighting, distance, minutes, departure));
            readyAt = departure.plusMinutes(minutes);
        }

        return new Journey(legs, waitingMinutes);
    }

    /** Next departure at {@code boarding} on {@code route} at or after {@code readyAt}. */
    private LocalDateTime nextDeparture(Route route, Stop boarding, LocalDateTime readyAt)
            throws InvalidRouteException {
        int offset = offsetMinutes(route, boarding);
        LocalTime serviceStart = route.getSchedule().getFirstDeparture().plusMinutes(offset);
        LocalTime serviceEnd = route.getSchedule().getLastDeparture().plusMinutes(offset);
        int frequency = route.getSchedule().getFrequencyMinutes();

        LocalDateTime candidate = readyAt.toLocalDate().atTime(serviceStart.getHour(), serviceStart.getMinute());
        if (candidate.isBefore(readyAt)) {
            long gap = Duration.between(candidate, readyAt).toMinutes();
            long steps = gap / frequency;
            if (gap % frequency != 0) {
                steps++;
            }
            candidate = candidate.plusMinutes(steps * frequency);
        }

        int roll = 0;
        while (candidate.toLocalTime().isAfter(serviceEnd) && roll++ < MAX_SERVICE_ROLL_DAYS) {
            candidate = candidate.toLocalDate().plusDays(1).atTime(serviceStart);
        }
        return candidate;
    }

    /** Travel minutes from the route's first stop to {@code boarding}; shared with ScheduleService. */
    public static int offsetMinutes(Route route, Stop boarding) throws InvalidRouteException {
        List<Stop> stops = route.getStops();
        List<Segment> segments = route.getSegments();
        int offset = 0;
        for (int i = 0; i < stops.size(); i++) {
            if (stops.get(i).equals(boarding)) {
                return offset;
            }
            if (i < segments.size()) {
                offset += segments.get(i).getTravelMinutes();
            }
        }
        throw new InvalidRouteException("route " + route.getId() + " does not serve stop " + boarding.getId());
    }
}
