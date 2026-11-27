// Role: Dijkstra search over (stop, current route) states, returning the best journey plus up to 2 alternatives.
// Inputs: Origin/destination stop ids, SearchCriteria, departure time, graph and a LegCostEstimator.
// Output: Ordered List of Journeys (best first, at most 3, distinct); empty list when no path exists.
// Threats: Overbooking of states at one stop, missing transfer-only-at-shared-stop rule, duplicate alternatives, null inputs.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.ArrayList, java.util.Comparator, java.util.HashMap, java.util.LinkedHashSet, java.util.List, java.util.Map, java.util.PriorityQueue, java.util.Set, netlink.fare.CheapestRanker, netlink.fare.FareCalculator, netlink.fare.FareStrategyFactory, netlink.model.Journey, netlink.model.Leg, netlink.model.PassengerCategory, netlink.model.Route, netlink.exception.ValidationException, netlink.exception.InvalidRouteException
package netlink.network;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.fare.CheapestRanker;
import netlink.fare.FareCalculator;
import netlink.fare.FareStrategyFactory;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.PassengerCategory;
import netlink.model.Route;

public final class RouteSearchService {

    private static final int TRANSFER_PENALTY_MINUTES = 5;
    private static final int FEWEST_TRANSFERS_WEIGHT = 1000;
    private static final int MAX_ALTERNATIVES = 2;
    private static final int MAX_OPTIONS = MAX_ALTERNATIVES + 1;

    private final NetworkGraph graph;
    private final LegCostEstimator costEstimator;
    private final JourneyPlanner planner;
    private final CheapestRanker cheapestRanker =
            new CheapestRanker(new FareCalculator(new FareStrategyFactory()), PassengerCategory.ADULT);

    public RouteSearchService(NetworkGraph graph, LegCostEstimator costEstimator) {
        if (graph == null || costEstimator == null) {
            throw new IllegalArgumentException("graph and cost estimator are required");
        }
        this.graph = graph;
        this.costEstimator = costEstimator;
        this.planner = new JourneyPlanner(graph);
    }

    public List<Journey> search(String originId, String destinationId, SearchCriteria criteria,
            LocalDateTime departureTime) throws ValidationException, InvalidRouteException {
        if (criteria == null) {
            throw new ValidationException("search criteria must not be null");
        }
        if (departureTime == null) {
            throw new ValidationException("departure time must not be null");
        }
        if (originId == null || destinationId == null) {
            throw new ValidationException("origin and destination are required");
        }
        if (originId.equals(destinationId)) {
            throw new ValidationException("origin and destination must differ");
        }
        graph.requireStop(originId);
        graph.requireStop(destinationId);

        if (criteria == SearchCriteria.CHEAPEST) {
            return cheapestOptions(originId, destinationId, departureTime);
        }
        return searchPaths(originId, destinationId, criteria, departureTime);
    }

    /**
     * Exact-fare CHEAPEST: the distance-weighted CHEAPEST path and the FASTEST path are both planned,
     * deduplicated, then ranked by the real fare. The candidate set is small because Dijkstra edge
     * costs stay a heuristic (distance); only the final ranking uses exact money.
     */
    private List<Journey> cheapestOptions(String originId, String destinationId, LocalDateTime departureTime)
            throws ValidationException, InvalidRouteException {
        List<Journey> candidates = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (SearchCriteria candidate : List.of(SearchCriteria.CHEAPEST, SearchCriteria.FASTEST)) {
            for (Journey journey : searchPaths(originId, destinationId, candidate, departureTime)) {
                if (seen.add(journeySignature(journey))) {
                    candidates.add(journey);
                }
            }
        }
        List<Journey> ranked = cheapestRanker.rank(candidates);
        return List.copyOf(ranked.subList(0, Math.min(MAX_OPTIONS, ranked.size())));
    }

    private static String journeySignature(Journey journey) {
        StringBuilder builder = new StringBuilder();
        for (Leg leg : journey.getLegs()) {
            builder.append(leg.getRoute().getId()).append(':')
                    .append(leg.getBoardingStop().getId()).append('>')
                    .append(leg.getAlightingStop().getId()).append(';');
        }
        return builder.toString();
    }

    private List<Journey> searchPaths(String originId, String destinationId, SearchCriteria criteria,
            LocalDateTime departureTime) throws ValidationException, InvalidRouteException {
        PathResult best = findPath(originId, destinationId, criteria, departureTime, Set.of());
        if (best == null) {
            return List.of();
        }

        List<PathResult> candidates = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        seen.add(best.signature());
        for (String routeId : best.routeIds()) {
            PathResult alternative = findPath(originId, destinationId, criteria, departureTime, Set.of(routeId));
            if (alternative != null && seen.add(alternative.signature())) {
                candidates.add(alternative);
            }
        }
        candidates.sort(pathOrder(criteria));

        List<Journey> journeys = new ArrayList<>();
        journeys.add(planner.plan(best.edges, departureTime));
        for (PathResult alternative : candidates) {
            if (journeys.size() > MAX_ALTERNATIVES) {
                break;
            }
            journeys.add(planner.plan(alternative.edges, departureTime));
        }
        return List.copyOf(journeys);
    }

    /**
     * Ranking: criteria cost, then transfers, then raw minutes. For FASTEST the cost is
     * minutes + 5 per change, so an equal cost means an equal weighted journey time and
     * fewer transfers wins the tie; for CHEAPEST/FEWEST_TRANSFERS raw minutes break the tie first
     * because their cost may ignore travel time.
     */
    private Comparator<PathResult> pathOrder(SearchCriteria criteria) {
        Comparator<PathResult> order = (left, right) -> left.cost.compareTo(right.cost);
        order = order.thenComparingInt(result -> result.transfers);
        if (criteria != SearchCriteria.FASTEST) {
            order = order.thenComparingInt(result -> result.minutes);
        }
        return order;
    }

    private Comparator<State> stateOrder(SearchCriteria criteria) {
        Comparator<State> order = (left, right) -> left.cost.compareTo(right.cost);
        order = order.thenComparingInt(state -> state.transfers);
        if (criteria != SearchCriteria.FASTEST) {
            order = order.thenComparingInt(state -> state.minutes);
        }
        return order.thenComparing(state -> state.stopId);
    }

    private PathResult findPath(String originId, String destinationId, SearchCriteria criteria,
            LocalDateTime departureTime, Set<String> bannedRoutes)
            throws ValidationException, InvalidRouteException {
        Comparator<State> order = stateOrder(criteria);
        PriorityQueue<State> queue = new PriorityQueue<>(order);
        Map<String, State> settled = new HashMap<>();
        queue.add(new State(originId, null, List.of(), BigDecimal.ZERO, 0, 0));

        while (!queue.isEmpty()) {
            State state = queue.poll();
            String key = state.key();
            State known = settled.get(key);
            if (known != null && order.compare(state, known) >= 0) {
                continue;
            }
            settled.put(key, state);

            if (state.stopId.equals(destinationId) && !state.edges.isEmpty()) {
                return new PathResult(state);
            }

            for (NetworkGraph.Edge edge : graph.edgesFrom(state.stopId)) {
                if (bannedRoutes.contains(edge.getRoute().getId())) {
                    continue;
                }
                boolean routeChange = state.route != null
                        && !state.route.getId().equals(edge.getRoute().getId());
                BigDecimal weight = weightOf(edge, criteria, routeChange, departureTime);
                State next = new State(edge.getTo().getId(), edge.getRoute(), append(state.edges, edge),
                        state.cost.add(weight), state.minutes + edge.getTravelMinutes(),
                        state.transfers + (routeChange ? 1 : 0));
                State existing = settled.get(next.key());
                if (existing == null || order.compare(next, existing) < 0) {
                    queue.add(next);
                }
            }
        }
        return null;
    }

    private BigDecimal weightOf(NetworkGraph.Edge edge, SearchCriteria criteria, boolean routeChange,
            LocalDateTime departureTime) throws ValidationException {
        switch (criteria) {
            case FASTEST:
                return BigDecimal.valueOf(edge.getTravelMinutes()
                        + (routeChange ? TRANSFER_PENALTY_MINUTES : 0));
            case FEWEST_TRANSFERS:
                return BigDecimal.valueOf((routeChange ? FEWEST_TRANSFERS_WEIGHT : 0)
                        + edge.getTravelMinutes());
            case CHEAPEST:
                Leg leg = new Leg(edge.getRoute(), edge.getFrom(), edge.getTo(), edge.getDistanceKm(),
                        edge.getTravelMinutes(), departureTime);
                BigDecimal cost = costEstimator.cost(leg);
                if (cost == null || cost.signum() < 0) {
                    throw new ValidationException("cost estimator returned an invalid cost " + cost
                            + " for " + leg);
                }
                return cost;
            default:
                throw new ValidationException("unsupported search criteria " + criteria);
        }
    }

    private static List<NetworkGraph.Edge> append(List<NetworkGraph.Edge> edges, NetworkGraph.Edge edge) {
        List<NetworkGraph.Edge> next = new ArrayList<>(edges.size() + 1);
        next.addAll(edges);
        next.add(edge);
        return next;
    }

    /** One Dijkstra frontier entry: arrival at a stop while riding a particular route. */
    private static final class State {

        private final String stopId;
        private final Route route;
        private final List<NetworkGraph.Edge> edges;
        private final BigDecimal cost;
        private final int minutes;
        private final int transfers;

        private State(String stopId, Route route, List<NetworkGraph.Edge> edges, BigDecimal cost,
                int minutes, int transfers) {
            this.stopId = stopId;
            this.route = route;
            this.edges = edges;
            this.cost = cost;
            this.minutes = minutes;
            this.transfers = transfers;
        }

        private String key() {
            return stopId + "|" + (route == null ? "-" : route.getId());
        }
    }

    /** A completed path with the numbers used for ranking. */
    private static final class PathResult {

        private final List<NetworkGraph.Edge> edges;
        private final BigDecimal cost;
        private final int minutes;
        private final int transfers;

        private PathResult(State state) {
            this.edges = List.copyOf(state.edges);
            this.cost = state.cost;
            this.minutes = state.minutes;
            this.transfers = state.transfers;
        }

        private Set<String> routeIds() {
            Set<String> ids = new LinkedHashSet<>();
            for (NetworkGraph.Edge edge : edges) {
                ids.add(edge.getRoute().getId());
            }
            return ids;
        }

        private String signature() {
            StringBuilder builder = new StringBuilder();
            for (NetworkGraph.Edge edge : edges) {
                builder.append(edge.getRoute().getId()).append(':')
                        .append(edge.getFrom().getId()).append('>')
                        .append(edge.getTo().getId()).append(';');
            }
            return builder.toString();
        }
    }
}
