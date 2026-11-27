// Role: Facade over VehicleLookup for availability and free-seat queries by route.
// Inputs: Route, departure LocalDateTime.
// Output: The vehicle, its free capacity, or the list of free seat numbers for numbered modes.
// Threats: Numbered seats leaking into counted modes, null departure, unknown route, seats freed twice.
// Stack: java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.Set, netlink.model.Route, netlink.model.Vehicle, netlink.exception.ValidationException
package netlink.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import netlink.exception.ValidationException;
import netlink.model.Route;
import netlink.model.Vehicle;

public final class VehicleService {

    private final VehicleLookup vehicleLookup;

    public VehicleService(VehicleLookup vehicleLookup) {
        if (vehicleLookup == null) {
            throw new IllegalArgumentException("a vehicle service needs a lookup");
        }
        this.vehicleLookup = vehicleLookup;
    }

    public Vehicle vehicleFor(Route route) throws ValidationException {
        return vehicleLookup.vehicleFor(route);
    }

    public int availableCount(Route route, LocalDateTime departure) throws ValidationException {
        if (departure == null) {
            throw new ValidationException("departure must not be null");
        }
        return vehicleLookup.vehicleFor(route).availableCount(departure);
    }

    /** Free seat numbers for numbered vehicles; empty for capacity-counted ones. */
    public List<Integer> availableSeats(Route route, LocalDateTime departure) throws ValidationException {
        if (departure == null) {
            throw new ValidationException("departure must not be null");
        }
        Vehicle vehicle = vehicleLookup.vehicleFor(route);
        Set<Integer> taken = vehicle.reservedSeats(departure);
        List<Integer> free = new ArrayList<>();
        for (int seat = 1; seat <= vehicle.getCapacity(); seat++) {
            if (!taken.contains(seat)) {
                free.add(seat);
            }
        }
        return List.copyOf(free);
    }
}
