// Role: Immutable record of capacity handed out by a vehicle booking (seats or a count).
// Inputs: Vehicle id, departure LocalDateTime, seat number (null for capacity-counted modes) and quantity.
// Output: A value object returned by reserve(), later embedded in Ticket and released by BookingService.
// Threats: Required early so Bookable compiles; equality must be exact or release will free the wrong seat.
// Stack: java.time.LocalDateTime, java.util.Objects
package netlink.booking;

import java.time.LocalDateTime;
import java.util.Objects;

public final class SeatAllocation {

    private final String vehicleId;
    private final LocalDateTime departure;
    private final Integer seatNumber;
    private final int quantity;

    public SeatAllocation(String vehicleId, LocalDateTime departure, Integer seatNumber, int quantity) {
        this.vehicleId = Objects.requireNonNull(vehicleId, "vehicleId");
        this.departure = Objects.requireNonNull(departure, "departure");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive, got " + quantity);
        }
        this.seatNumber = seatNumber;
        this.quantity = quantity;
    }

    public String getVehicleId() {
        return vehicleId;
    }

    public LocalDateTime getDeparture() {
        return departure;
    }

    /** Seat number for Bus and Tram, or null for Metro capacity bookings. */
    public Integer getSeatNumber() {
        return seatNumber;
    }

    public int getQuantity() {
        return quantity;
    }

    public boolean isSeatNumbered() {
        return seatNumber != null;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SeatAllocation)) {
            return false;
        }
        SeatAllocation that = (SeatAllocation) other;
        return quantity == that.quantity
                && vehicleId.equals(that.vehicleId)
                && departure.equals(that.departure)
                && Objects.equals(seatNumber, that.seatNumber);
    }

    @Override
    public int hashCode() {
        return Objects.hash(vehicleId, departure, seatNumber, quantity);
    }

    @Override
    public String toString() {
        return "SeatAllocation[vehicle=" + vehicleId + ", departure=" + departure
                + ", seat=" + (seatNumber == null ? "counted" : seatNumber.toString())
                + ", quantity=" + quantity + "]";
    }
}
