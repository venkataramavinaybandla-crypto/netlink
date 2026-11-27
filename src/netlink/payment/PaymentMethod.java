// Role: One payment instrument's charge and refund behaviour.
// Inputs: Amount and Passenger for pay; the original Transaction and amount for refund.
// Output: A CHARGE Transaction on pay, a REFUND Transaction on refund, plus the instrument's mask.
// Threats: Leaking full card data, refunding without a link to the charge, swallowing a decline.
// Stack: java.math.BigDecimal, netlink.model.PaymentType, netlink.model.Passenger, netlink.model.Transaction, netlink.exception.PaymentFailedException
package netlink.payment;

import java.math.BigDecimal;

import netlink.exception.PaymentFailedException;
import netlink.model.Passenger;
import netlink.model.PaymentType;
import netlink.model.Transaction;

public interface PaymentMethod {

    Transaction pay(BigDecimal amount, Passenger passenger) throws PaymentFailedException;

    Transaction refund(Transaction original, BigDecimal amount) throws PaymentFailedException;

    PaymentType type();

    /** Masked instrument stored on Transactions: the UPI id, "****" plus last 4 digits, or "WALLET". */
    default String maskedInstrument() {
        return type().name();
    }
}
