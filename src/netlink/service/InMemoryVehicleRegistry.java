// Role: In-memory registry holding exactly one vehicle per route, built by mode.
// Inputs: A list of Routes (static factory) and Route lookups.
// Output: Bus(40)/MetroTrain(300)/Tram(30) per route, keyed by route id; ValidationException when missing.
// Threats: Duplicate route ids overwriting a vehicle, capacity default drift, null routes, mode/vehicle mismatch.
// Stack: java.util.List, java.util.Map, java.util.concurrent.ConcurrentHashMap, netlink.model.Bus, netlink.model.MetroTrain, netlink.model.Tram, netlink.model.Route, netlink.model.Vehicle, netlink.model.TransportMode, netlink.exception.ValidationException
package netlink.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import netlink.exception.ValidationException;
import netlink.model.Bus;
import netlink.model.MetroTrain;
import netlink.model.Route;
import netlink.model.Tram;
import netlink.model.TransportMode;
import netlink.model.Vehicle;

public final class InMemoryVehicleRegistry implements VehicleLookup {

    private final Map<String, Vehicle> byRouteId = new ConcurrentHashMap<>();

    private InMemoryVehicleRegistry() {
    }

    /** Builds one vehicle per route, chosen by the route's mode. */
    public static InMemoryVehicleRegistry fromRoutes(List<Route> routes) throws ValidationException {
        if (routes == null) {
            throw new ValidationException("routes must not be null");
        }
        InMemoryVehicleRegistry registry = new InMemoryVehicleRegistry();
        for (Route route : routes) {
            if (route == null) {
                throw new ValidationException("routes must not contain null");
            }
            if (registry.byRouteId.containsKey(route.getId())) {
                throw new ValidationException("duplicate vehicle for route " + route.getId());
            }
            registry.byRouteId.put(route.getId(), create(route));
        }
        return registry;
    }

    private static Vehicle create(Route route) throws ValidationException {
        TransportMode mode = route.getMode();
        switch (mode) {
            case BUS:
                return new Bus(route.getId());
            case METRO:
                return new MetroTrain(route.getId());
            case TRAM:
                return new Tram(route.getId());
            default:
                throw new ValidationException("no vehicle type for mode " + mode);
        }
    }

    @Override
    public Vehicle vehicleFor(Route route) throws ValidationException {
        if (route == null) {
            throw new ValidationException("route must not be null");
        }
        Vehicle vehicle = byRouteId.get(route.getId());
        if (vehicle == null) {
            throw new ValidationException("no vehicle registered for route " + route.getId());
        }
        return vehicle;
    }

    public int size() {
        return byRouteId.size();
    }
}
