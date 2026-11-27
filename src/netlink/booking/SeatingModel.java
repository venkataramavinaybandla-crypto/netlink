// Role: Enumerates how a mode allocates capacity: numbered seats or a counted total.
// Inputs: Nothing; fixed constants NUMBERED, COUNTED.
// Output: The seating model reported by a BookingPolicy.
// Threats: Counted mode assumed to expose seat numbers, numbered mode overbooked past capacity.
// Stack: java.lang.Enum
package netlink.booking;

public enum SeatingModel {
    NUMBERED,
    COUNTED
}
