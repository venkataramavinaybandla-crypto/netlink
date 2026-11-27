// Role: Always-succeeding payment stub that counts charges and refunds atomically.
// Inputs: Passenger and amount on charge; reference and amount on refund.
// Output: A synthetic reference String, plus thread-safe chargeCount()/refundCount() for tests.
// Threats: Non-atomic counters under concurrency, stub left in production silently taking no money.
// Stack: java.math.BigDecimal, java.util.concurrent.atomic.AtomicInteger, netlink.model.Passenger
package netlink.booking;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.model.Passenger;

public final class StubPaymentPort implements PaymentPort {

    private final AtomicInteger charges = new AtomicInteger();
    private final AtomicInteger refunds = new AtomicInteger();

    @Override
    public String charge(Passenger passenger, BigDecimal amount) {
        if (passenger == null || amount == null) {
            throw new IllegalArgumentException("a charge needs a passenger and an amount");
        }
        return "STUB-PAY-" + charges.incrementAndGet();
    }

    @Override
    public String refund(String paymentReference, BigDecimal amount) {
        if (paymentReference == null || amount == null) {
            throw new IllegalArgumentException("a refund needs a reference and an amount");
        }
        return "STUB-REFUND-" + refunds.incrementAndGet();
    }

    public int chargeCount() {
        return charges.get();
    }

    public int refundCount() {
        return refunds.get();
    }
}
