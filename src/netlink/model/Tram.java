// Role: Tram vehicle with numbered seats, default capacity 30.
// Inputs: vehicle id and optional capacity (must be positive).
// Output: A Bookable Tram whose reserves return explicit seat numbers.
// Threats: Zero/blank id, zero or negative capacity, releasing a seat twice inflating availability.
// Stack: netlink.exception.ValidationException, netlink.model.Vehicle, netlink.model.TransportMode
package netlink.model;

import netlink.exception.ValidationException;

public final class Tram extends Vehicle {

    public static final int DEFAULT_CAPACITY = 30;

    public Tram(String id) throws ValidationException {
        this(id, DEFAULT_CAPACITY);
    }

    public Tram(String id, int capacity) throws ValidationException {
        super(id, TransportMode.TRAM, capacity);
    }

    @Override
    protected boolean usesSeatNumbers() {
        return true;
    }
}
