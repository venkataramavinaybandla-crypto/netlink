// Role: Enumerates travel pass products with duration, price and mode scope.
// Inputs: Nothing; fixed constants from context.md 5.5.
// Output: Duration in days, INR price and a mode scope Set (empty means all modes).
// Threats: Wrong validity boundary (inclusive last day), MONTHLY_METRO wrongly covering Bus/Tram, price drift.
// Stack: java.lang.Enum, java.math.BigDecimal, java.util.Set, netlink.model.TransportMode
package netlink.model;

import java.math.BigDecimal;
import java.util.Set;

public enum PassType {

    DAY(1, "100.00", Set.of()),
    WEEKLY(7, "500.00", Set.of()),
    MONTHLY(30, "1500.00", Set.of()),
    MONTHLY_METRO(30, "1000.00", Set.of(TransportMode.METRO));

    private final int durationDays;
    private final BigDecimal price;
    private final Set<TransportMode> scope;

    PassType(int durationDays, String price, Set<TransportMode> scope) {
        this.durationDays = durationDays;
        this.price = new BigDecimal(price);
        this.scope = Set.copyOf(scope);
    }

    public int getDurationDays() {
        return durationDays;
    }

    public BigDecimal getPrice() {
        return price;
    }

    /** Empty means all modes. */
    public Set<TransportMode> getScope() {
        return scope;
    }

    public boolean covers(TransportMode mode) {
        if (mode == null) {
            return false;
        }
        return scope.isEmpty() || scope.contains(mode);
    }
}
