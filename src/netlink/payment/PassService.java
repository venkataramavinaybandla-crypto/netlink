// Role: Sells travel passes and answers coverage questions from the passes on file.
// Inputs: PassRepository, PaymentPort, Clock, Passenger/PassType for purchase, Passenger/Leg for coverage.
// Output: A saved TravelPass, active-pass lists, Optional best pass and validation/expiry exceptions.
// Threats: Paid-but-unsaved passes, coverage granted after validTo, scope ignored, other passengers' passes used.
// Stack: java.time.Clock, java.time.LocalDateTime, java.util.ArrayList, java.util.Comparator, java.util.List, java.util.Optional, netlink.booking.PaymentPort, netlink.fare.PassCoverage, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassType, netlink.model.TravelPass, netlink.repository.PassRepository, netlink.exception.PassExpiredException, netlink.exception.PaymentFailedException, netlink.exception.ValidationException
package netlink.payment;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import netlink.booking.PaymentPort;
import netlink.exception.PassExpiredException;
import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.fare.PassCoverage;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassType;
import netlink.model.TravelPass;
import netlink.repository.PassRepository;

public final class PassService implements PassCoverage {

    private final PassRepository passes;
    private final PaymentPort paymentPort;
    private final Clock clock;

    public PassService(PassRepository passes, PaymentPort paymentPort, Clock clock) {
        if (passes == null || paymentPort == null || clock == null) {
            throw new IllegalArgumentException("a pass service needs a repository, payments and a clock");
        }
        this.passes = passes;
        this.paymentPort = paymentPort;
        this.clock = clock;
    }

    /** Charges the pass price first; a failed charge leaves no pass behind. */
    public TravelPass purchase(Passenger passenger, PassType type)
            throws ValidationException, PaymentFailedException {
        if (passenger == null) {
            throw new ValidationException("a pass purchase needs a passenger");
        }
        if (type == null) {
            throw new ValidationException("a pass purchase needs a pass type");
        }
        paymentPort.charge(passenger, type.getPrice());
        LocalDateTime validFrom = LocalDateTime.now(clock);
        TravelPass pass = new TravelPass(passenger.getId(), type, validFrom, type.getPrice());
        passes.save(pass);
        return pass;
    }

    public List<TravelPass> activePasses(String passengerId, LocalDateTime at) {
        if (passengerId == null || at == null) {
            return List.of();
        }
        List<TravelPass> active = new ArrayList<>();
        for (TravelPass pass : passes.findByPassenger(passengerId)) {
            if (pass.isValidAt(at)) {
                active.add(pass);
            }
        }
        active.sort(Comparator.comparing(TravelPass::getValidTo));
        return List.copyOf(active);
    }

    @Override
    public boolean covers(Passenger passenger, Leg leg) {
        return bestPassFor(passenger, leg).isPresent();
    }

    /** The covering pass that lasts longest, preferring the narrower scoped pass on equal expiry. */
    public Optional<TravelPass> bestPassFor(Passenger passenger, Leg leg) {
        if (passenger == null || leg == null || leg.getDeparture() == null) {
            return Optional.empty();
        }
        TravelPass best = null;
        for (TravelPass pass : passes.findByPassenger(passenger.getId())) {
            if (!pass.isValidAt(leg.getDeparture()) || !pass.covers(leg.getMode())) {
                continue;
            }
            if (best == null || isBetter(pass, best)) {
                best = pass;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean isBetter(TravelPass candidate, TravelPass current) {
        int byExpiry = candidate.getValidTo().compareTo(current.getValidTo());
        if (byExpiry != 0) {
            return byExpiry > 0;
        }
        return candidate.getType().getScope().size() > current.getType().getScope().size();
    }

    public TravelPass requireValid(String passId, String passengerId, LocalDateTime at)
            throws ValidationException, PassExpiredException {
        if (passId == null || passId.isBlank()) {
            throw new ValidationException("pass id must not be blank");
        }
        if (passengerId == null || passengerId.isBlank()) {
            throw new ValidationException("passenger id must not be blank");
        }
        if (at == null) {
            throw new ValidationException("the travel time must not be null");
        }
        TravelPass pass = passes.findById(passId)
                .orElseThrow(() -> new ValidationException("unknown pass " + passId));
        if (!passengerId.equals(pass.getPassengerId())) {
            throw new ValidationException("pass " + passId + " belongs to another passenger");
        }
        if (!pass.isValidAt(at)) {
            throw new PassExpiredException("pass " + passId + " (" + pass.getType()
                    + ") is not valid at " + at + "; it covers " + pass.getValidFrom()
                    + " to " + pass.getValidTo());
        }
        return pass;
    }
}
