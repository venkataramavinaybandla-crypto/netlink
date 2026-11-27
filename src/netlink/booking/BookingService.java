// Role: Books a Journey (validate, price, reserve, charge, persist) and cancels a Ticket with refunds.
// Inputs: Passenger, Journey, ticket/passenger id, FareCalculator, PolicyFactory, VehicleLookup, PaymentPort, TicketRepository, Clock.
// Output: A CONFIRMED Ticket after a fully successful booking; a CANCELLED Ticket after a refund.
// Threats: Overbooking on partial failure, charged-but-not-booked, double refund, seat leaks, clock drift.
// Stack: java.math.BigDecimal, java.math.RoundingMode, java.time.Clock, java.time.Duration, java.time.LocalDateTime, java.util.ArrayList, java.util.List, netlink.fare.FareBreakdown, netlink.fare.FareCalculator, netlink.model.Journey, netlink.model.Leg, netlink.model.Passenger, netlink.model.Ticket, netlink.model.TicketStatus, netlink.model.Validation, netlink.exception.BookingWindowException, netlink.exception.InvalidTicketStateException, netlink.exception.PaymentFailedException, netlink.exception.SeatUnavailableException, netlink.exception.ValidationException, netlink.repository.TicketRepository, netlink.service.VehicleLookup
package netlink.booking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import netlink.exception.BookingWindowException;
import netlink.exception.InvalidTicketStateException;
import netlink.exception.PaymentFailedException;
import netlink.exception.SeatUnavailableException;
import netlink.exception.ValidationException;
import netlink.fare.FareBreakdown;
import netlink.fare.FareCalculator;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.Ticket;
import netlink.model.TicketStatus;
import netlink.model.Validation;
import netlink.repository.TicketRepository;
import netlink.service.VehicleLookup;

public final class BookingService {

    public static final String NO_CHARGE_REFERENCE = "NO-CHARGE";

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int REFUND_SCALE = 10;

    private final FareCalculator fareCalculator;
    private final PolicyFactory policyFactory;
    private final VehicleLookup vehicleLookup;
    private final PaymentPort paymentPort;
    private final TicketRepository ticketRepository;
    private final Clock clock;

    public BookingService(FareCalculator fareCalculator, PolicyFactory policyFactory,
            VehicleLookup vehicleLookup, PaymentPort paymentPort, TicketRepository ticketRepository,
            Clock clock) {
        if (fareCalculator == null || policyFactory == null || vehicleLookup == null
                || paymentPort == null || ticketRepository == null || clock == null) {
            throw new IllegalArgumentException("every BookingService dependency is required");
        }
        this.fareCalculator = fareCalculator;
        this.policyFactory = policyFactory;
        this.vehicleLookup = vehicleLookup;
        this.paymentPort = paymentPort;
        this.ticketRepository = ticketRepository;
        this.clock = clock;
    }

    public Ticket book(Passenger passenger, Journey journey) throws ValidationException, BookingWindowException,
            SeatUnavailableException, PaymentFailedException {
        Validation.requireNonNull(passenger, "booking passenger");
        Validation.requireNonNull(journey, "booking journey");
        List<Leg> legs = journey.getLegs();
        if (legs.isEmpty()) {
            throw new ValidationException("a booking needs at least one leg");
        }
        validateLegs(legs);

        LocalDateTime now = LocalDateTime.now(clock);
        for (Leg leg : legs) {
            policyFactory.forBooking(leg.getMode()).validateWindow(leg.getDeparture(), now);
        }

        FareBreakdown breakdown = fareCalculator.fare(journey, passenger);
        List<SeatAllocation> allocations = new ArrayList<>(legs.size());
        try {
            for (Leg leg : legs) {
                allocations.add(vehicleLookup.vehicleFor(leg.getRoute()).reserve(leg.getDeparture(), null));
            }
        } catch (SeatUnavailableException | ValidationException failure) {
            releaseReserved(legs, allocations);
            throw failure;
        }

        BigDecimal total = breakdown.total();
        String reference = NO_CHARGE_REFERENCE;
        if (total.signum() > 0) {
            try {
                reference = paymentPort.charge(passenger, total);
            } catch (PaymentFailedException failure) {
                releaseReserved(legs, allocations);
                throw failure;
            }
        }

        Ticket ticket = new Ticket(passenger.getId(), legs, allocations, breakdown.legFares(), total,
                reference, now);
        ticketRepository.save(ticket);
        return ticket;
    }

    public Ticket cancel(String ticketId, String passengerId) throws ValidationException,
            InvalidTicketStateException, PaymentFailedException {
        Validation.requireText(ticketId, "ticket id");
        Validation.requireText(passengerId, "passenger id");
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ValidationException("unknown ticket " + ticketId));
        if (!passengerId.equals(ticket.getPassengerId())) {
            throw new ValidationException("ticket " + ticketId + " belongs to another passenger");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        synchronized (ticket) {
            if (ticket.getStatus() != TicketStatus.CONFIRMED) {
                throw new InvalidTicketStateException("ticket " + ticketId + " is already "
                        + ticket.getStatus());
            }
            List<Leg> legs = ticket.getLegs();
            if (!legs.get(0).getDeparture().isAfter(now)) {
                throw new InvalidTicketStateException("ticket " + ticketId + " has already departed at "
                        + legs.get(0).getDeparture());
            }

            BigDecimal refund = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            for (int index = 0; index < legs.size(); index++) {
                Leg leg = legs.get(index);
                BigDecimal percent = policyFactory.forCancellation(leg.getMode())
                        .refundPercent(Duration.between(now, leg.getDeparture()));
                BigDecimal legRefund = ticket.getPaidFares().get(index).multiply(percent)
                        .divide(HUNDRED, REFUND_SCALE, RoundingMode.HALF_UP);
                refund = refund.add(FareCalculator.round(legRefund));
            }

            if (refund.signum() > 0) {
                paymentPort.refund(ticket.getPaymentReference(), refund);
            }
            releaseReserved(legs, ticket.getAllocations());
            ticket.cancel(now, refund);
            ticketRepository.save(ticket);
            return ticket;
        }
    }

    public List<Ticket> ticketsFor(String passengerId) {
        if (passengerId == null || passengerId.isBlank()) {
            return List.of();
        }
        return ticketRepository.findByPassenger(passengerId);
    }

    private static void validateLegs(List<Leg> legs) throws ValidationException {
        for (int index = 1; index < legs.size(); index++) {
            Leg previous = legs.get(index - 1);
            Leg current = legs.get(index);
            if (!previous.getAlightingStop().equals(current.getBoardingStop())) {
                throw new ValidationException("leg " + index + " boards at "
                        + current.getBoardingStop().getId() + " but leg " + (index - 1)
                        + " alights at " + previous.getAlightingStop().getId());
            }
            if (current.getDeparture().isBefore(previous.getDeparture())) {
                throw new ValidationException("leg " + index + " departs at " + current.getDeparture()
                        + " before leg " + (index - 1) + " at " + previous.getDeparture());
            }
        }
    }

    private void releaseReserved(List<Leg> legs, List<SeatAllocation> allocations)
            throws ValidationException {
        for (int index = 0; index < allocations.size(); index++) {
            vehicleLookup.vehicleFor(legs.get(index).getRoute()).release(allocations.get(index));
        }
    }
}
