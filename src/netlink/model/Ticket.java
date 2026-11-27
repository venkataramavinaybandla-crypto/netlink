// Role: A confirmed booking: legs, per-leg seat allocations and paid fares, total, status and refund.
// Inputs: passenger id, legs, allocations, per-leg fares, total paid, payment reference, booked-at time.
// Output: Immutable booking data plus a synchronized CONFIRMED-to-CANCELLED transition (id TKT-000001).
// Threats: Double cancel or double refund, allocation/fare lists out of step with legs, id collisions, mutable lists.
// Stack: java.math.BigDecimal, java.math.RoundingMode, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.concurrent.atomic.AtomicLong, netlink.booking.SeatAllocation, netlink.exception.InvalidTicketStateException, netlink.exception.ValidationException, netlink.model.contract.Identifiable
package netlink.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import netlink.booking.SeatAllocation;
import netlink.exception.InvalidTicketStateException;
import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;

public final class Ticket implements Identifiable {

    private static final AtomicLong SEQUENCE = new AtomicLong();

    private final String id;
    private final String passengerId;
    private final List<Leg> legs;
    private final List<SeatAllocation> allocations;
    private final List<BigDecimal> paidFares;
    private final BigDecimal totalPaid;
    private final String paymentReference;
    private final LocalDateTime bookedAt;

    private volatile TicketStatus status = TicketStatus.CONFIRMED;
    private volatile LocalDateTime cancelledAt;
    private volatile BigDecimal refundAmount = BigDecimal.ZERO.setScale(2);

    public Ticket(String passengerId, List<Leg> legs, List<SeatAllocation> allocations,
            List<BigDecimal> paidFares, BigDecimal totalPaid, String paymentReference,
            LocalDateTime bookedAt) throws ValidationException {
        this(nextId(), passengerId, legs, allocations, paidFares, totalPaid, paymentReference, bookedAt);
    }

    private Ticket(String id, String passengerId, List<Leg> legs, List<SeatAllocation> allocations,
            List<BigDecimal> paidFares, BigDecimal totalPaid, String paymentReference,
            LocalDateTime bookedAt) throws ValidationException {
        this.id = id;
        this.passengerId = Validation.requireText(passengerId, "ticket passenger id");
        if (legs == null || legs.isEmpty()) {
            throw new ValidationException("a ticket needs at least one leg");
        }
        if (allocations == null || allocations.size() != legs.size()) {
            throw new ValidationException("a ticket needs one seat allocation per leg");
        }
        if (paidFares == null || paidFares.size() != legs.size()) {
            throw new ValidationException("a ticket needs one paid fare per leg");
        }
        for (Leg leg : legs) {
            Validation.requireNonNull(leg, "ticket leg");
        }
        for (SeatAllocation allocation : allocations) {
            Validation.requireNonNull(allocation, "ticket seat allocation");
        }
        for (BigDecimal fare : paidFares) {
            Validation.requireNonNull(fare, "ticket leg fare");
            if (fare.signum() < 0) {
                throw new ValidationException("ticket leg fares must not be negative, got " + fare);
            }
        }
        this.legs = List.copyOf(new ArrayList<>(legs));
        this.allocations = List.copyOf(new ArrayList<>(allocations));
        this.paidFares = List.copyOf(new ArrayList<>(paidFares));
        Validation.requireNonNull(totalPaid, "ticket total paid");
        if (totalPaid.signum() < 0) {
            throw new ValidationException("ticket total must not be negative, got " + totalPaid);
        }
        this.totalPaid = totalPaid.setScale(2, RoundingMode.HALF_UP);
        this.paymentReference = Validation.requireText(paymentReference, "ticket payment reference");
        this.bookedAt = Validation.requireNonNull(bookedAt, "ticket booked at");
    }

    /** Restore factory for persistence: keeps the stored id and advances the generator past it. */
    public static Ticket restore(String id, String passengerId, List<Leg> legs,
            List<SeatAllocation> allocations, List<BigDecimal> paidFares, BigDecimal totalPaid,
            String paymentReference, LocalDateTime bookedAt) throws ValidationException {
        Ticket ticket = new Ticket(id, passengerId, legs, allocations, paidFares, totalPaid,
                paymentReference, bookedAt);
        bumpSequence(id);
        return ticket;
    }

    private static String nextId() {
        return "TKT-" + String.format("%06d", SEQUENCE.incrementAndGet());
    }

    private static void bumpSequence(String id) throws ValidationException {
        if (id == null || !id.matches("TKT-\\d{6,}")) {
            throw new ValidationException("invalid ticket id " + id);
        }
        long value = Long.parseLong(id.substring(4));
        SEQUENCE.updateAndGet(current -> Math.max(current, value));
    }

    @Override
    public String getId() {
        return id;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public List<Leg> getLegs() {
        return legs;
    }

    public List<SeatAllocation> getAllocations() {
        return allocations;
    }

    public List<BigDecimal> getPaidFares() {
        return paidFares;
    }

    public BigDecimal getTotalPaid() {
        return totalPaid;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public boolean isConfirmed() {
        return status == TicketStatus.CONFIRMED;
    }

    /** Compare-and-sets CONFIRMED to CANCELLED; a second call always fails. */
    public synchronized void cancel(LocalDateTime when, BigDecimal refund) throws InvalidTicketStateException,
            ValidationException {
        if (status != TicketStatus.CONFIRMED) {
            throw new InvalidTicketStateException("ticket " + id + " is already " + status);
        }
        Validation.requireNonNull(when, "ticket cancelled at");
        Validation.requireNonNull(refund, "ticket refund amount");
        if (refund.signum() < 0) {
            throw new ValidationException("ticket refund must not be negative, got " + refund);
        }
        this.status = TicketStatus.CANCELLED;
        this.cancelledAt = when;
        this.refundAmount = refund.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public String toString() {
        return "Ticket[" + id + ", passenger=" + passengerId + ", legs=" + legs.size()
                + ", total=" + totalPaid + ", status=" + status + "]";
    }
}
