// Role: Metro train with capacity-counted booking (no seat numbers), default capacity 300.
// Inputs: vehicle id and optional capacity (must be positive).
// Output: A Bookable MetroTrain whose reserves decrement available capacity.
// Threats: Counted releases decrementing another passenger's slot, negative capacity, overbooking under threads.
// Stack: netlink.exception.ValidationException, netlink.model.Vehicle, netlink.model.TransportMode
package netlink.model;

import netlink.exception.ValidationException;

public final class MetroTrain extends Vehicle {

    public static final int DEFAULT_CAPACITY = 300;

    public MetroTrain(String id) throws ValidationException {
        this(id, DEFAULT_CAPACITY);
    }

    public MetroTrain(String id, int capacity) throws ValidationException {
        super(id, TransportMode.METRO, capacity);
    }

    @Override
    protected boolean usesSeatNumbers() {
        return false;
    }
}
