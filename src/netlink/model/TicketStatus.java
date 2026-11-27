// Role: Enumerates the lifecycle states of a ticket.
// Inputs: Nothing; fixed constants CONFIRMED, CANCELLED, COMPLETED.
// Output: The status values used by booking and cancellation guards.
// Threats: Re-cancelling a CANCELLED ticket, completing a cancelled one, illegal state transitions.
// Stack: java.lang.Enum
package netlink.model;

public enum TicketStatus {
    CONFIRMED,
    CANCELLED,
    COMPLETED
}
