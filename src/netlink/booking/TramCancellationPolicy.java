// Role: Tram refund tiers: 75% from 1 hour, 0% below 1 hour.
// Inputs: Duration until departure (zero or negative means already departed).
// Output: BigDecimal refund percent 75 or 0.
// Threats: Boundary drift at exactly 1 hour, refunds after departure, percent scale errors.
// Stack: java.math.BigDecimal, java.time.Duration
package netlink.booking;

import java.math.BigDecimal;
import java.time.Duration;

public final class TramCancellationPolicy implements CancellationPolicy {

    private static final Duration ONE_HOUR = Duration.ofHours(1);

    private static final BigDecimal SEVENTY_FIVE = new BigDecimal("75");
    private static final BigDecimal NOTHING = new BigDecimal("0");

    @Override
    public BigDecimal refundPercent(Duration untilDeparture) {
        if (untilDeparture == null) {
            throw new IllegalArgumentException("time until departure is required");
        }
        if (untilDeparture.isZero() || untilDeparture.isNegative()) {
            return NOTHING;
        }
        return untilDeparture.compareTo(ONE_HOUR) >= 0 ? SEVENTY_FIVE : NOTHING;
    }
}
