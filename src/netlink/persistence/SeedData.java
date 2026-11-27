// Role: Builds the seed NetLink network (12 stops, 5 routes, schedules) from context.md section 6.
// Inputs: Nothing; fixed stop names, route stop orders, kilometre distances and per-mode minutes-per-km.
// Output: A NetworkGraph with bidirectional segments and daily 06:00-22:00 schedules.
// Threats: Typos in stop names breaking transfers, wrong minutes-per-km, missing stops, duplicate routes.
// Stack: java.math.BigDecimal, java.time.LocalTime, java.util.LinkedHashMap, java.util.Map, java.util.List, java.util.Locale, netlink.model.Stop, netlink.model.Segment, netlink.model.Route, netlink.model.Schedule, netlink.model.TransportMode, netlink.network.NetworkGraph, netlink.exception.ValidationException, netlink.exception.InvalidRouteException
package netlink.persistence;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.model.Route;
import netlink.model.Schedule;
import netlink.model.Segment;
import netlink.model.Stop;
import netlink.model.TransportMode;
import netlink.network.NetworkGraph;

public final class SeedData {

    public static final LocalTime SERVICE_START = LocalTime.of(6, 0);
    public static final LocalTime SERVICE_END = LocalTime.of(22, 0);
    public static final int METRO_FREQUENCY_MINUTES = 10;
    public static final int BUS_TRAM_FREQUENCY_MINUTES = 15;
    public static final int METRO_MINUTES_PER_KM = 2;
    public static final int TRAM_MINUTES_PER_KM = 3;
    public static final int BUS_MINUTES_PER_KM = 4;

    private static final String[] STOP_NAMES = {
        "Central", "Airport", "TechPark", "University", "OldTown", "Lakeside",
        "Market", "Harbor", "Stadium", "Hillcrest", "Greenfield", "Junction"
    };

    private SeedData() {
    }

    public static String stopId(String name) {
        return name.toUpperCase(java.util.Locale.ROOT).replace(" ", "");
    }

    public static NetworkGraph buildNetwork() throws ValidationException, InvalidRouteException {
        NetworkGraph graph = new NetworkGraph();
        Map<String, Stop> stops = new LinkedHashMap<>();
        for (String name : STOP_NAMES) {
            Stop stop = new Stop(stopId(name), name);
            graph.addStop(stop);
            stops.put(name, stop);
        }

        addRoute(graph, stops, "RED", "Metro Red Line", TransportMode.METRO,
                new String[] {"Airport", "TechPark", "Central", "OldTown", "Harbor"},
                new int[] {6, 4, 3, 5}, METRO_MINUTES_PER_KM, METRO_FREQUENCY_MINUTES);

        addRoute(graph, stops, "BLUE", "Metro Blue Line", TransportMode.METRO,
                new String[] {"University", "Central", "Market", "Stadium"},
                new int[] {4, 3, 6}, METRO_MINUTES_PER_KM, METRO_FREQUENCY_MINUTES);

        addRoute(graph, stops, "BUS101", "Bus 101", TransportMode.BUS,
                new String[] {"Central", "Market", "Lakeside", "Greenfield"},
                new int[] {2, 3, 4}, BUS_MINUTES_PER_KM, BUS_TRAM_FREQUENCY_MINUTES);

        addRoute(graph, stops, "BUS202", "Bus 202", TransportMode.BUS,
                new String[] {"TechPark", "University", "Junction", "Hillcrest"},
                new int[] {3, 5, 7}, BUS_MINUTES_PER_KM, BUS_TRAM_FREQUENCY_MINUTES);

        addRoute(graph, stops, "TRAM1", "Tram T1", TransportMode.TRAM,
                new String[] {"OldTown", "Market", "Junction"},
                new int[] {3, 4}, TRAM_MINUTES_PER_KM, BUS_TRAM_FREQUENCY_MINUTES);

        return graph;
    }

    private static void addRoute(NetworkGraph graph, Map<String, Stop> stops, String id, String name,
            TransportMode mode, String[] stopNames, int[] distancesKm, int minutesPerKm, int frequencyMinutes)
            throws ValidationException, InvalidRouteException {
        Stop[] routeStops = new Stop[stopNames.length];
        for (int i = 0; i < stopNames.length; i++) {
            routeStops[i] = stops.get(stopNames[i]);
        }
        Segment[] segments = new Segment[distancesKm.length];
        for (int i = 0; i < distancesKm.length; i++) {
            segments[i] = new Segment(routeStops[i], routeStops[i + 1],
                    BigDecimal.valueOf(distancesKm[i]), minutes(distancesKm[i], minutesPerKm));
        }
        Schedule schedule = new Schedule(id, SERVICE_START, SERVICE_END, frequencyMinutes);
        graph.addRoute(new Route(id, name, mode, java.util.List.of(routeStops),
                java.util.List.of(segments), schedule));
    }

    private static int minutes(int distanceKm, int minutesPerKm) {
        return Math.max(1, (int) Math.ceil(distanceKm * (double) minutesPerKm));
    }
}
