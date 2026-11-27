// Role: Bus refund tiers: 90% from 2 hours, 50% from 30 minutes, 0% under 30 minutes.
// Inputs: Duration until departure (zero or negative means already departed).
// Output: BigDecimal refund percent 90, 50 or 0.
// Threats: Boundary drift at exactly 2 hours or 30 minutes, refunds after departure, percent scale errors.
// Stack: java.math.BigDecimal, java.time.Duration
package netlink.booking;

import java.math.BigDecimal;
import java.time.Duration;

public final class BusCancellationPolicy implements CancellationPolicy {

    private static final Duration TWO_HOURS = Duration.ofHours(2);
    private static final Duration THIRTY_MINUTES = Duration.ofMinutes(30);

    private static final BigDecimal NINETY = new BigDecimal("90");
    private static final BigDecimal FIFTY = new BigDecimal("50");
    private static final BigDecimal NOTHING = new BigDecimal("0");

    @Override
    public BigDecimal refundPercent(Duration untilDeparture) {
        if (untilDeparture == null) {
            throw new IllegalArgumentException("time until departure is required");
        }
        if (untilDeparture.isZero() || untilDeparture.isNegative()) {
            return NOTHING;
        }
        if (untilDeparture.compareTo(TWO_HOURS) >= 0) {
            return NINETY;
        }
        if (untilDeparture.compareTo(THIRTY_MINUTES) >= 0) {
            return FIFTY;
        }
        return NOTHING;
    }
}
