// Role: PaymentPort implementation: charge through the passenger's saved method and cap refunds per charge.
// Inputs: TransactionRepository, Clock, saved PaymentMethod per passenger, charge references and refund amounts.
// Output: Transaction ids as references; CHARGE/REFUND records saved, FAILED records kept for declines.
// Threats: Refunding more than was charged, unknown references, lost failure records, method or map races.
// Stack: java.math.BigDecimal, java.time.Clock, java.time.LocalDateTime, java.util.Map, java.util.concurrent.ConcurrentHashMap, netlink.booking.PaymentPort, netlink.exception.PaymentFailedException, netlink.exception.ValidationException, netlink.model.Passenger, netlink.model.PaymentStatus, netlink.model.Transaction, netlink.model.TransactionKind, netlink.repository.TransactionRepository
package netlink.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import netlink.booking.PaymentPort;
import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Passenger;
import netlink.model.PaymentStatus;
import netlink.model.Transaction;
import netlink.model.TransactionKind;
import netlink.repository.TransactionRepository;

public final class PaymentService implements PaymentPort {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final TransactionRepository transactions;
    private final Clock clock;
    private final Map<String, PaymentMethod> methodsByPassenger = new ConcurrentHashMap<>();
    private final Map<String, Issued> issuedByReference = new ConcurrentHashMap<>();
    private final Map<String, BigDecimal> refundedByReference = new ConcurrentHashMap<>();

    public PaymentService(TransactionRepository transactions, Clock clock) {
        if (transactions == null || clock == null) {
            throw new IllegalArgumentException("a payment service needs a transaction repository and a clock");
        }
        this.transactions = transactions;
        this.clock = clock;
    }

    public void setMethod(String passengerId, PaymentMethod method) throws ValidationException {
        if (passengerId == null || passengerId.isBlank()) {
            throw new ValidationException("passenger id must not be blank");
        }
        if (method == null) {
            throw new ValidationException("payment method must not be null");
        }
        methodsByPassenger.put(passengerId, method);
    }

    /** Saved method for the passenger, defaulting to a wallet payment. */
    public PaymentMethod methodFor(String passengerId) {
        return methodsByPassenger.computeIfAbsent(passengerId, id -> new WalletPayment(clock));
    }

    @Override
    public String charge(Passenger passenger, BigDecimal amount) throws PaymentFailedException {
        if (passenger == null || amount == null || amount.signum() <= 0) {
            throw new PaymentFailedException("a charge needs a passenger and a positive amount");
        }
        PaymentMethod method = methodFor(passenger.getId());
        Transaction transaction;
        try {
            transaction = method.pay(amount, passenger);
        } catch (PaymentFailedException failure) {
            recordFailure(passenger, amount, method);
            throw failure;
        }
        transactions.save(transaction);
        issuedByReference.put(transaction.getId(), new Issued(transaction, method));
        refundedByReference.put(transaction.getId(), ZERO);
        return transaction.getId();
    }

    @Override
    public String refund(String paymentReference, BigDecimal amount)
            throws ValidationException, PaymentFailedException {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new ValidationException("payment reference must not be blank");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("refund amount must be positive, got " + amount);
        }
        Issued issued = issuedByReference.get(paymentReference);
        if (issued == null) {
            throw new ValidationException("unknown payment reference " + paymentReference);
        }
        synchronized (issued) {
            BigDecimal already = refundedByReference.getOrDefault(paymentReference, ZERO);
            BigDecimal cumulative = already.add(amount);
            if (cumulative.compareTo(issued.original.getAmount()) > 0) {
                throw new PaymentFailedException("refund " + amount + " would exceed the charged "
                        + issued.original.getAmount() + " for " + paymentReference
                        + " (already refunded " + already + ")");
            }
            Transaction refund = issued.method.refund(issued.original, amount);
            refundedByReference.put(paymentReference, cumulative);
            transactions.save(refund);
            return refund.getId();
        }
    }

    public BigDecimal refundedTotal(String paymentReference) {
        return refundedByReference.getOrDefault(paymentReference, ZERO);
    }

    private void recordFailure(Passenger passenger, BigDecimal amount, PaymentMethod method)
            throws PaymentFailedException {
        try {
            Transaction failed = new Transaction(passenger.getId(), amount, method.type(),
                    TransactionKind.CHARGE, PaymentStatus.FAILED, LocalDateTime.now(clock),
                    method.maskedInstrument(), null, method.maskedInstrument());
            transactions.save(failed);
        } catch (ValidationException failure) {
            throw new PaymentFailedException("could not record the failed charge", failure);
        }
    }

    /** The original transaction and the method that produced it, guarded for refund capping. */
    private static final class Issued {

        private final Transaction original;
        private final PaymentMethod method;

        private Issued(Transaction original, PaymentMethod method) {
            this.original = original;
            this.method = method;
        }
    }
}
