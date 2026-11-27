// Role: Abstract base for every bookable vehicle; owns per-departure, thread-safe capacity state.
// Inputs: id, TransportMode, capacity; reserve/release/availability calls and reserved-seat inspection.
// Output: SeatAllocation on success, SeatUnavailableException when full or seat taken, availability counts.
// Threats: Races causing overbooking, double release corrupting counts, bad seat numbers, unbounded departure map.
// Stack: java.time.LocalDateTime, java.util.Map, java.util.HashMap, java.util.Set, java.util.Collections, java.util.IdentityHashMap, java.util.Objects, java.util.concurrent.ConcurrentHashMap, netlink.booking.SeatAllocation, netlink.exception.SeatUnavailableException, netlink.exception.ValidationException, netlink.model.contract.Bookable, netlink.model.contract.Identifiable
package netlink.model;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import netlink.booking.SeatAllocation;
import netlink.exception.SeatUnavailableException;
import netlink.exception.ValidationException;
import netlink.model.contract.Bookable;
import netlink.model.contract.Identifiable;

public abstract class Vehicle implements Identifiable, Bookable {

    private final String id;
    private final TransportMode mode;
    private final int capacity;
    private final Map<LocalDateTime, DepartureState> departures = new ConcurrentHashMap<>();

    protected Vehicle(String id, TransportMode mode, int capacity) throws ValidationException {
        this.id = Validation.requireText(id, "vehicle id");
        this.mode = Validation.requireNonNull(mode, "vehicle mode");
        this.capacity = Validation.requirePositive(capacity, "vehicle capacity");
    }

    /** True when seats carry numbers (Bus, Tram); false for capacity counting (Metro). */
    protected abstract boolean usesSeatNumbers();

    @Override
    public String getId() {
        return id;
    }

    public TransportMode getMode() {
        return mode;
    }

    public int getCapacity() {
        return capacity;
    }

    @Override
    public boolean hasAvailability(LocalDateTime departure) {
        return availableCount(departure) > 0;
    }

    @Override
    public int availableCount(LocalDateTime departure) {
        Objects.requireNonNull(departure, "departure");
        DepartureState state = departures.get(departure);
        if (state == null) {
            return capacity;
        }
        synchronized (state) {
            return capacity - usedCapacity(state);
        }
    }

    @Override
    public SeatAllocation reserve(LocalDateTime departure, Integer requestedSeat)
            throws SeatUnavailableException, ValidationException {
        Objects.requireNonNull(departure, "departure");
        DepartureState state = departures.computeIfAbsent(departure, key -> new DepartureState());
        synchronized (state) {
            SeatAllocation allocation;
            if (usesSeatNumbers()) {
                int seat;
                if (requestedSeat == null) {
                    seat = firstFreeSeat(state);
                    if (seat < 1) {
                        throw new SeatUnavailableException(describe() + " is full at " + departure);
                    }
                } else {
                    if (requestedSeat < 1 || requestedSeat > capacity) {
                        throw new ValidationException("seat " + requestedSeat + " is outside 1.." + capacity
                                + " for " + id);
                    }
                    if (state.seats.containsKey(requestedSeat)) {
                        throw new SeatUnavailableException("seat " + requestedSeat + " is already taken on "
                                + describe() + " at " + departure);
                    }
                    if (state.seats.size() >= capacity) {
                        throw new SeatUnavailableException(describe() + " is full at " + departure);
                    }
                    seat = requestedSeat;
                }
                allocation = new SeatAllocation(id, departure, seat, 1);
                state.seats.put(seat, allocation);
            } else {
                if (state.counted.size() >= capacity) {
                    throw new SeatUnavailableException(describe() + " is full at " + departure);
                }
                allocation = new SeatAllocation(id, departure, null, 1);
                state.counted.add(allocation);
            }
            return allocation;
        }
    }

    @Override
    public void release(SeatAllocation allocation) {
        if (allocation == null) {
            throw new IllegalArgumentException("allocation must not be null");
        }
        if (!id.equals(allocation.getVehicleId())) {
            throw new IllegalArgumentException("allocation belongs to vehicle " + allocation.getVehicleId()
                    + ", not " + id);
        }
        DepartureState state = departures.get(allocation.getDeparture());
        if (state == null) {
            return;
        }
        synchronized (state) {
            if (allocation.getSeatNumber() != null) {
                state.seats.remove(allocation.getSeatNumber(), allocation);
            } else {
                state.counted.remove(allocation);
            }
        }
    }

    /** Seats currently held on a departure (empty for capacity-counted modes). */
    public Set<Integer> reservedSeats(LocalDateTime departure) {
        Objects.requireNonNull(departure, "departure");
        DepartureState state = departures.get(departure);
        if (state == null) {
            return Set.of();
        }
        synchronized (state) {
            return Set.copyOf(state.seats.keySet());
        }
    }

    private int usedCapacity(DepartureState state) {
        return usesSeatNumbers() ? state.seats.size() : state.counted.size();
    }

    private int firstFreeSeat(DepartureState state) {
        for (int seat = 1; seat <= capacity; seat++) {
            if (!state.seats.containsKey(seat)) {
                return seat;
            }
        }
        return -1;
    }

    private String describe() {
        return mode.getDisplayName() + " " + id;
    }

    @Override
    public String toString() {
        return describe() + " [capacity=" + capacity + "]";
    }

    /** Capacity state for one departure; all reads/writes happen while holding its monitor. */
    private static final class DepartureState {
        private final Map<Integer, SeatAllocation> seats = new HashMap<>();
        private final Set<SeatAllocation> counted = Collections.newSetFromMap(new IdentityHashMap<>());
    }
}
