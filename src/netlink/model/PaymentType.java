// Role: Enumerates the payment instruments a passenger can use.
// Inputs: Nothing; fixed constants UPI, CARD, WALLET.
// Output: The instrument recorded on every Transaction and chosen by PaymentFactory.
// Threats: New instrument added without a factory registration, instrument confused with payment status.
// Stack: java.lang.Enum
package netlink.model;

public enum PaymentType {
    UPI,
    CARD,
    WALLET
}
