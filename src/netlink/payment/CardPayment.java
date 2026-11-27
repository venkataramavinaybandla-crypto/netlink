// Role: Card payment method validating the number with Luhn and keeping only its last four digits.
// Inputs: A card number (spaces/dashes allowed), a Clock, and the amount/passenger per payment.
// Output: CHARGE/SUCCESS Transactions on pay; REFUND/REFUND_PENDING on refund; mask "****" + last 4.
// Threats: Storing or logging the full PAN, Luhn skipped on a wrong digit, non-digit input accepted, wrong length.
// Stack: java.math.BigDecimal, java.time.Clock, java.time.LocalDateTime, netlink.model.Passenger, netlink.model.PaymentStatus, netlink.model.PaymentType, netlink.model.Transaction, netlink.model.TransactionKind, netlink.exception.PaymentFailedException, netlink.exception.ValidationException
package netlink.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Passenger;
import netlink.model.PaymentStatus;
import netlink.model.PaymentType;
import netlink.model.Transaction;
import netlink.model.TransactionKind;

public final class CardPayment implements PaymentMethod {

    private static final int CARD_LENGTH = 16;

    private final String last4;
    private final Clock clock;

    public CardPayment(String cardNumber, Clock clock) throws ValidationException {
        String digits = normalise(cardNumber);
        if (!digits.matches("\\d{" + CARD_LENGTH + "}")) {
            throw new ValidationException("a card number must be exactly 16 digits");
        }
        if (!passesLuhn(digits)) {
            throw new ValidationException("card number failed the Luhn check");
        }
        if (clock == null) {
            throw new ValidationException("a card payment needs a clock");
        }
        this.last4 = digits.substring(digits.length() - 4);
        this.clock = clock;
    }

    private static String normalise(String cardNumber) throws ValidationException {
        if (cardNumber == null) {
            throw new ValidationException("card number must not be null");
        }
        return cardNumber.replace(" ", "").replace("-", "");
    }

    /** Luhn checksum over the digit string. */
    private static boolean passesLuhn(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int index = digits.length() - 1; index >= 0; index--) {
            int digit = digits.charAt(index) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    public String getLast4() {
        return last4;
    }

    @Override
    public Transaction pay(BigDecimal amount, Passenger passenger) throws PaymentFailedException {
        requireAmount(amount, "card charge amount");
        if (passenger == null) {
            throw new PaymentFailedException("a card charge needs a passenger");
        }
        return build(passenger.getId(), amount, TransactionKind.CHARGE, PaymentStatus.SUCCESS, null);
    }

    @Override
    public Transaction refund(Transaction original, BigDecimal amount) throws PaymentFailedException {
        requireAmount(amount, "card refund amount");
        if (original == null) {
            throw new PaymentFailedException("a card refund needs the original transaction");
        }
        return build(original.getPassengerId(), amount, TransactionKind.REFUND,
                PaymentStatus.REFUND_PENDING, original.getId());
    }

    @Override
    public PaymentType type() {
        return PaymentType.CARD;
    }

    @Override
    public String maskedInstrument() {
        return "****" + last4;
    }

    private Transaction build(String passengerId, BigDecimal amount, TransactionKind kind,
            PaymentStatus status, String linkedId) throws PaymentFailedException {
        try {
            return new Transaction(passengerId, amount, PaymentType.CARD, kind, status,
                    LocalDateTime.now(clock), "****" + last4, linkedId, "****" + last4);
        } catch (ValidationException failure) {
            throw new PaymentFailedException("could not record the card " + kind, failure);
        }
    }

    private static void requireAmount(BigDecimal amount, String field) throws PaymentFailedException {
        if (amount == null || amount.signum() <= 0) {
            throw new PaymentFailedException(field + " must be positive, got " + amount);
        }
    }

    @Override
    public String toString() {
        return "CardPayment[last4=" + last4 + "]";
    }
}
