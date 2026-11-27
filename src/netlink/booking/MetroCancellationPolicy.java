// Role: Metro refund tiers: 80% from 1 hour, 40% from 15 minutes, 0% under 15 minutes.
// Inputs: Duration until departure (zero or negative means already departed).
// Output: BigDecimal refund percent 80, 40 or 0.
// Threats: Boundary drift at exactly 1 hour or 15 minutes, refunds after departure, percent scale errors.
// Stack: java.math.BigDecimal, java.time.Duration
package netlink.booking;

import java.math.BigDecimal;
import java.time.Duration;

public final class MetroCancellationPolicy implements CancellationPolicy {

    private static final Duration ONE_HOUR = Duration.ofHours(1);
    private static final Duration FIFTEEN_MINUTES = Duration.ofMinutes(15);

    private static final BigDecimal EIGHTY = new BigDecimal("80");
    private static final BigDecimal FORTY = new BigDecimal("40");
    private static final BigDecimal NOTHING = new BigDecimal("0");

    @Override
    public BigDecimal refundPercent(Duration untilDeparture) {
        if (untilDeparture == null) {
            throw new IllegalArgumentException("time until departure is required");
        }
        if (untilDeparture.isZero() || untilDeparture.isNegative()) {
            return NOTHING;
        }
        if (untilDeparture.compareTo(ONE_HOUR) >= 0) {
            return EIGHTY;
        }
        if (untilDeparture.compareTo(FIFTEEN_MINUTES) >= 0) {
            return FORTY;
        }
        return NOTHING;
    }
}
