// Role: Undirected adjacency-list graph of stops and route segments carrying route/mode metadata.
// Inputs: Stops and Routes added at build time; lookups by stop or route id.
// Output: Validated stops/routes and bidirectional Edge lists for the search.
// Threats: Duplicate ids, route segments joining unknown stops, one-way edges from a missed reverse, null input.
// Stack: java.math.BigDecimal, java.util.Map, java.util.List, java.util.ArrayList, java.util.LinkedHashMap, java.util.HashMap, java.util.Collections, java.util.Collection, netlink.model.Stop, netlink.model.Route, netlink.model.Segment, netlink.exception.ValidationException, netlink.exception.InvalidRouteException
package netlink.network;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.model.Route;
import netlink.model.Segment;
import netlink.model.Stop;

public final class NetworkGraph {

    private final Map<String, Stop> stops = new LinkedHashMap<>();
    private final Map<String, List<Edge>> adjacency = new HashMap<>();
    private final Map<String, Route> routes = new LinkedHashMap<>();

    public void addStop(Stop stop) throws ValidationException {
        if (stop == null) {
            throw new ValidationException("stop must not be null");
        }
        if (stops.containsKey(stop.getId())) {
            throw new ValidationException("duplicate stop id " + stop.getId());
        }
        stops.put(stop.getId(), stop);
        adjacency.put(stop.getId(), new ArrayList<>());
    }

    public void addRoute(Route route) throws ValidationException, InvalidRouteException {
        if (route == null) {
            throw new ValidationException("route must not be null");
        }
        if (routes.containsKey(route.getId())) {
            throw new ValidationException("duplicate route id " + route.getId());
        }
        for (Stop stop : route.getStops()) {
            if (!stops.containsKey(stop.getId())) {
                throw new InvalidRouteException("route " + route.getId() + " uses unknown stop " + stop.getId());
            }
        }
        for (Segment segment : route.getSegments()) {
            addEdge(new Edge(route, segment.getFrom(), segment.getTo(), segment.getDistanceKm(),
                    segment.getTravelMinutes()));
            addEdge(new Edge(route, segment.getTo(), segment.getFrom(), segment.getDistanceKm(),
                    segment.getTravelMinutes()));
        }
        routes.put(route.getId(), route);
    }

    private void addEdge(Edge edge) {
        adjacency.get(edge.getFrom().getId()).add(edge);
    }

    public Stop requireStop(String stopId) throws ValidationException, InvalidRouteException {
        if (stopId == null) {
            throw new ValidationException("stop id must not be null");
        }
        Stop stop = stops.get(stopId);
        if (stop == null) {
            throw new InvalidRouteException("unknown stop " + stopId);
        }
        return stop;
    }

    public Route requireRoute(String routeId) throws ValidationException, InvalidRouteException {
        if (routeId == null) {
            throw new ValidationException("route id must not be null");
        }
        Route route = routes.get(routeId);
        if (route == null) {
            throw new InvalidRouteException("unknown route " + routeId);
        }
        return route;
    }

    public List<Edge> edgesFrom(String stopId) throws InvalidRouteException {
        List<Edge> edges = adjacency.get(stopId);
        if (edges == null) {
            throw new InvalidRouteException("unknown stop " + stopId);
        }
        return Collections.unmodifiableList(edges);
    }

    public Collection<Stop> getStops() {
        return Collections.unmodifiableCollection(stops.values());
    }

    public Collection<Route> getRoutes() {
        return Collections.unmodifiableCollection(routes.values());
    }

    public int stopCount() {
        return stops.size();
    }

    public int routeCount() {
        return routes.size();
    }

    /** A directed traversal of one segment on one route, in one of the two directions. */
    public static final class Edge {

        private final Route route;
        private final Stop from;
        private final Stop to;
        private final BigDecimal distanceKm;
        private final int travelMinutes;

        private Edge(Route route, Stop from, Stop to, BigDecimal distanceKm, int travelMinutes) {
            this.route = route;
            this.from = from;
            this.to = to;
            this.distanceKm = distanceKm;
            this.travelMinutes = travelMinutes;
        }

        public Route getRoute() {
            return route;
        }

        public Stop getFrom() {
            return from;
        }

        public Stop getTo() {
            return to;
        }

        public BigDecimal getDistanceKm() {
            return distanceKm;
        }

        public int getTravelMinutes() {
            return travelMinutes;
        }

        @Override
        public String toString() {
            return route.getId() + ":" + from.getId() + "->" + to.getId();
        }
    }
}
