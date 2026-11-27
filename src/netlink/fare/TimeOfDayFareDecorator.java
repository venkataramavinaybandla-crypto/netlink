// Role: Applies peak/off-peak pricing: bus and tram 1.20 in peak, metro 0.90 outside peak.
// Inputs: Inner FareStrategy and a Leg (mode plus departure LocalDateTime).
// Output: Unrounded adjusted fare; unchanged for other modes.
// Threats: Wrong peak window edges (10:00 and 20:00 must be off-peak), applying metro discount in peak, null time.
// Stack: java.math.BigDecimal, java.time.LocalTime, netlink.model.Leg, netlink.model.TransportMode
package netlink.fare;

import java.math.BigDecimal;
import java.time.LocalTime;

import netlink.model.Leg;
import netlink.model.TransportMode;

public final class TimeOfDayFareDecorator extends FareDecorator {

    public static final LocalTime MORNING_PEAK_START = LocalTime.of(8, 0);
    public static final LocalTime MORNING_PEAK_END = LocalTime.of(10, 0);
    public static final LocalTime EVENING_PEAK_START = LocalTime.of(17, 0);
    public static final LocalTime EVENING_PEAK_END = LocalTime.of(20, 0);

    public static final BigDecimal PEAK_MULTIPLIER = new BigDecimal("1.20");
    public static final BigDecimal METRO_OFF_PEAK_MULTIPLIER = new BigDecimal("0.90");

    public TimeOfDayFareDecorator(FareStrategy delegate) {
        super(delegate);
    }

    /** Peak windows are start-inclusive and end-exclusive. */
    public static boolean isPeak(LocalTime time) {
        if (time == null) {
            throw new IllegalArgumentException("departure time must not be null");
        }
        boolean morning = !time.isBefore(MORNING_PEAK_START) && time.isBefore(MORNING_PEAK_END);
        boolean evening = !time.isBefore(EVENING_PEAK_START) && time.isBefore(EVENING_PEAK_END);
        return morning || evening;
    }

    @Override
    protected BigDecimal adjust(BigDecimal innerFare, Leg leg) {
        if (leg == null || leg.getDeparture() == null) {
            throw new IllegalArgumentException("time-of-day pricing needs a leg departure time");
        }
        boolean peak = isPeak(leg.getDeparture().toLocalTime());
        TransportMode mode = leg.getMode();
        if (mode == TransportMode.BUS || mode == TransportMode.TRAM) {
            return peak ? innerFare.multiply(PEAK_MULTIPLIER) : innerFare;
        }
        if (mode == TransportMode.METRO) {
            return peak ? innerFare : innerFare.multiply(METRO_OFF_PEAK_MULTIPLIER);
        }
        return innerFare;
    }
}
