// Role: Enumerates transaction outcomes for payments and refunds.
// Inputs: Nothing; fixed constants SUCCESS, FAILED, REFUND_PENDING, REFUNDED.
// Output: The status values stored on every Transaction record.
// Threats: Marking a refund REFUNDED before it settles, losing FAILED records that seats depend on.
// Stack: java.lang.Enum
package netlink.model;

public enum PaymentStatus {
    SUCCESS,
    FAILED,
    REFUND_PENDING,
    REFUNDED
}
