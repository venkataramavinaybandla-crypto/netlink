// Role: Bus vehicle with numbered seats, default capacity 40.
// Inputs: vehicle id and optional capacity (must be positive).
// Output: A Bookable Bus whose reserves return explicit seat numbers.
// Threats: Zero/blank id, zero or negative capacity, seat numbering gaps, capacity changed after construction.
// Stack: netlink.exception.ValidationException, netlink.model.Vehicle, netlink.model.TransportMode
package netlink.model;

import netlink.exception.ValidationException;

public final class Bus extends Vehicle {

    public static final int DEFAULT_CAPACITY = 40;

    public Bus(String id) throws ValidationException {
        this(id, DEFAULT_CAPACITY);
    }

    public Bus(String id, int capacity) throws ValidationException {
        super(id, TransportMode.BUS, capacity);
    }

    @Override
    protected boolean usesSeatNumbers() {
        return true;
    }
}
