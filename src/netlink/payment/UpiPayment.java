// Role: UPI payment method validating name@bank ids and recording SUCCESS charges with pending refunds.
// Inputs: A UPI id, a Clock, and the amount/passenger per payment.
// Output: CHARGE/SUCCESS Transactions on pay; REFUND/REFUND_PENDING Transactions on refund (wallet untouched).
// Threats: Malformed ids accepted, refunds marked settled when they are only queued, wrong timestamp source.
// Stack: java.math.BigDecimal, java.time.Clock, java.time.LocalDateTime, java.util.regex.Pattern, netlink.model.Passenger, netlink.model.PaymentStatus, netlink.model.PaymentType, netlink.model.Transaction, netlink.model.TransactionKind, netlink.exception.PaymentFailedException, netlink.exception.ValidationException
package netlink.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Passenger;
import netlink.model.PaymentStatus;
import netlink.model.PaymentType;
import netlink.model.Transaction;
import netlink.model.TransactionKind;

public final class UpiPayment implements PaymentMethod {

    private static final Pattern UPI_ID = Pattern.compile("^[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}$");

    private final String upiId;
    private final Clock clock;

    public UpiPayment(String upiId, Clock clock) throws ValidationException {
        if (upiId == null || !UPI_ID.matcher(upiId).matches()) {
            throw new ValidationException("invalid UPI id: " + upiId);
        }
        if (clock == null) {
            throw new ValidationException("a UPI payment needs a clock");
        }
        this.upiId = upiId;
        this.clock = clock;
    }

    public String getUpiId() {
        return upiId;
    }

    @Override
    public Transaction pay(BigDecimal amount, Passenger passenger) throws PaymentFailedException {
        requireAmount(amount, "UPI charge amount");
        if (passenger == null) {
            throw new PaymentFailedException("a UPI charge needs a passenger");
        }
        return build(passenger.getId(), amount, TransactionKind.CHARGE, PaymentStatus.SUCCESS, null);
    }

    @Override
    public Transaction refund(Transaction original, BigDecimal amount) throws PaymentFailedException {
        requireAmount(amount, "UPI refund amount");
        if (original == null) {
            throw new PaymentFailedException("a UPI refund needs the original transaction");
        }
        return build(original.getPassengerId(), amount, TransactionKind.REFUND,
                PaymentStatus.REFUND_PENDING, original.getId());
    }

    @Override
    public PaymentType type() {
        return PaymentType.UPI;
    }

    @Override
    public String maskedInstrument() {
        return upiId;
    }

    private Transaction build(String passengerId, BigDecimal amount, TransactionKind kind,
            PaymentStatus status, String linkedId) throws PaymentFailedException {
        try {
            return new Transaction(passengerId, amount, PaymentType.UPI, kind, status,
                    LocalDateTime.now(clock), upiId, linkedId, upiId);
        } catch (ValidationException failure) {
            throw new PaymentFailedException("could not record the UPI " + kind, failure);
        }
    }

    private static void requireAmount(BigDecimal amount, String field) throws PaymentFailedException {
        if (amount == null || amount.signum() <= 0) {
            throw new PaymentFailedException(field + " must be positive, got " + amount);
        }
    }

    @Override
    public String toString() {
        return "UpiPayment[" + upiId + "]";
    }
}
