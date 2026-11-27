// Role: Distinguishes money taken from a passenger from money returned to them.
// Inputs: Nothing; fixed constants CHARGE, REFUND.
// Output: The kind stored on every Transaction so refunds can be linked to their charge.
// Threats: A refund recorded as a charge inflating revenue, missing kind checks in reports.
// Stack: java.lang.Enum
package netlink.model;

public enum TransactionKind {
    CHARGE,
    REFUND
}
