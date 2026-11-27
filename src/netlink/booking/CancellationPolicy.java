// Role: Per-mode cancellation refund percentage contract.
// Inputs: Duration from now until the leg departure; zero or negative means departed.
// Output: Refund percent as BigDecimal (0 to 100), applied by BookingService with FareCalculator.round.
// Threats: Non-inclusive lower bounds, refunds after departure, percent vs fraction confusion.
// Stack: java.math.BigDecimal, java.time.Duration
package netlink.booking;

import java.math.BigDecimal;
import java.time.Duration;

public interface CancellationPolicy {

    /** Refund percent (90 means 90%) for the time remaining before departure. */
    BigDecimal refundPercent(Duration untilDeparture);
}
