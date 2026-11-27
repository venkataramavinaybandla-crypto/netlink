// Role: An immutable money movement record (charge or refund) with a mutable settlement status.
// Inputs: passenger id, amount, PaymentType, TransactionKind, initial PaymentStatus, timestamp, reference, linked id, mask.
// Output: A TXN-000001 identified record; status changes only through a synchronized method.
// Threats: Storing a full card number, refunds losing their link to the charge, lost FAILED records, double settlement.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.concurrent.atomic.AtomicLong, netlink.model.contract.Identifiable, netlink.exception.ValidationException
package netlink.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;

public final class Transaction implements Identifiable {

    private static final AtomicLong SEQUENCE = new AtomicLong();

    private final String id;
    private final String passengerId;
    private final BigDecimal amount;
    private final PaymentType type;
    private final TransactionKind kind;
    private final LocalDateTime timestamp;
    private final String reference;
    private final String linkedTransactionId;
    private final String maskedInstrument;

    private volatile PaymentStatus status;

    public Transaction(String passengerId, BigDecimal amount, PaymentType type, TransactionKind kind,
            PaymentStatus status, LocalDateTime timestamp, String reference, String linkedTransactionId,
            String maskedInstrument) throws ValidationException {
        this("TXN-" + String.format("%06d", SEQUENCE.incrementAndGet()), passengerId, amount, type, kind,
                status, timestamp, reference, linkedTransactionId, maskedInstrument);
    }

    private Transaction(String id, String passengerId, BigDecimal amount, PaymentType type,
            TransactionKind kind, PaymentStatus status, LocalDateTime timestamp, String reference,
            String linkedTransactionId, String maskedInstrument) throws ValidationException {
        this.id = id;
        this.passengerId = Validation.requireText(passengerId, "transaction passenger id");
        Validation.requireNonNull(amount, "transaction amount");
        if (amount.signum() < 0) {
            throw new ValidationException("transaction amount must not be negative, got " + amount);
        }
        this.amount = amount.setScale(2, java.math.RoundingMode.HALF_UP);
        this.type = Validation.requireNonNull(type, "transaction payment type");
        this.kind = Validation.requireNonNull(kind, "transaction kind");
        this.status = Validation.requireNonNull(status, "transaction status");
        this.timestamp = Validation.requireNonNull(timestamp, "transaction timestamp");
        this.reference = Validation.requireText(reference, "transaction reference");
        this.linkedTransactionId = linkedTransactionId;
        this.maskedInstrument = Validation.requireText(maskedInstrument, "transaction masked instrument");
    }

    /** Restore factory for persistence: keeps the stored id and status, and advances the generator. */
    public static Transaction restore(String id, String passengerId, BigDecimal amount, PaymentType type,
            TransactionKind kind, PaymentStatus status, LocalDateTime timestamp, String reference,
            String linkedTransactionId, String maskedInstrument) throws ValidationException {
        if (id == null || !id.matches("TXN-\\d{6,}")) {
            throw new ValidationException("invalid transaction id " + id);
        }
        Transaction transaction = new Transaction(id, passengerId, amount, type, kind, status, timestamp,
                reference, linkedTransactionId, maskedInstrument);
        long value = Long.parseLong(id.substring(4));
        SEQUENCE.updateAndGet(current -> Math.max(current, value));
        return transaction;
    }

    @Override
    public String getId() {
        return id;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentType getType() {
        return type;
    }

    public TransactionKind getKind() {
        return kind;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getReference() {
        return reference;
    }

    public String getLinkedTransactionId() {
        return linkedTransactionId;
    }

    public String getMaskedInstrument() {
        return maskedInstrument;
    }

    public synchronized void updateStatus(PaymentStatus newStatus) throws ValidationException {
        this.status = Validation.requireNonNull(newStatus, "transaction status");
    }

    @Override
    public String toString() {
        return "Transaction[" + id + ", passenger=" + passengerId + ", " + kind + " " + amount
                + " via " + type + " (" + maskedInstrument + "), status=" + status
                + (linkedTransactionId == null ? "" : ", linked=" + linkedTransactionId) + "]";
    }
}
