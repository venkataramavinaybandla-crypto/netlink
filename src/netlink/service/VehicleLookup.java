// Role: Lookup contract mapping a Route to the Vehicle that serves it.
// Inputs: A Route.
// Output: The Vehicle for that route, or ValidationException when none is registered.
// Threats: Silent reuse of one vehicle across routes, null route, registry drift from the graph.
// Stack: netlink.model.Route, netlink.model.Vehicle, netlink.exception.ValidationException
package netlink.service;

import netlink.exception.ValidationException;
import netlink.model.Route;
import netlink.model.Vehicle;

public interface VehicleLookup {

    Vehicle vehicleFor(Route route) throws ValidationException;
}
