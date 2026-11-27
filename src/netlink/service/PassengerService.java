// Role: Registers passengers with P### ids, enforces category/age rules and tops up wallets.
// Inputs: name, age, PassengerCategory for registration; passenger id and amount for top-up.
// Output: A saved Passenger, Optional/List lookups, or the new wallet balance.
// Threats: Duplicate ids under threads, control characters in names, CHILD/age drift, topping up unknown passengers.
// Stack: java.math.BigDecimal, java.util.List, java.util.Optional, java.util.concurrent.atomic.AtomicInteger, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.Validation, netlink.repository.PassengerRepository, netlink.exception.ValidationException
package netlink.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.exception.ValidationException;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.Validation;
import netlink.repository.PassengerRepository;

public final class PassengerService {

    private static final int MAX_NAME_LENGTH = 60;
    private static final int MAX_AGE = 120;

    private final PassengerRepository passengers;
    private final AtomicInteger sequence = new AtomicInteger();

    public PassengerService(PassengerRepository passengers) {
        if (passengers == null) {
            throw new IllegalArgumentException("a passenger service needs a repository");
        }
        this.passengers = passengers;
    }

    public Passenger register(String name, int age, PassengerCategory category) throws ValidationException {
        validateName(name);
        if (age < 0 || age > MAX_AGE) {
            throw new ValidationException("passenger age must be between 0 and " + MAX_AGE + ", got " + age);
        }
        Validation.requireNonNull(category, "passenger category");
        if (category == PassengerCategory.CHILD && age >= 5) {
            throw new ValidationException("a CHILD passenger must be under 5, got age " + age);
        }
        if (category != PassengerCategory.CHILD && age < 5) {
            throw new ValidationException("a passenger under 5 must be CHILD, got " + category);
        }
        String id = String.format("P%03d", sequence.incrementAndGet());
        Passenger passenger = new Passenger(id, name, age, category);
        passengers.save(passenger);
        return passenger;
    }

    public Optional<Passenger> find(String id) {
        return passengers.findById(id);
    }

    public List<Passenger> all() {
        return passengers.findAll();
    }

    public BigDecimal topUp(String passengerId, BigDecimal amount) throws ValidationException {
        Validation.requireText(passengerId, "passenger id");
        Passenger passenger = passengers.findById(passengerId)
                .orElseThrow(() -> new ValidationException("unknown passenger " + passengerId));
        return passenger.getWallet().topUp(amount);
    }

    /** Bumps the id generator past a restored id so new registrations never collide. */
    public void ensureSequenceAbove(String id) throws ValidationException {
        if (id == null || !id.matches("P\\d{3,}")) {
            throw new ValidationException("invalid passenger id " + id);
        }
        int value = Integer.parseInt(id.substring(1));
        sequence.updateAndGet(current -> Math.max(current, value));
    }

    private static void validateName(String name) throws ValidationException {
        Validation.requireText(name, "passenger name");
        if (name.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("passenger name must be at most " + MAX_NAME_LENGTH
                    + " characters, got " + name.length());
        }
        if (name.chars().anyMatch(Character::isISOControl)) {
            throw new ValidationException("passenger name must not contain control characters or newlines");
        }
    }
}
