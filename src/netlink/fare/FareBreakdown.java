// Role: Immutable per-leg priced result: rounded fare per leg, covered flag per leg, and the total.
// Inputs: One BigDecimal fare per leg, one covered Boolean per leg, and the summed total.
// Output: Immutable value object with indexed accessors used by booking and the UI.
// Threats: Mismatched list sizes, total disagreeing with the leg sum, mutable list leaking, null entries.
// Stack: java.math.BigDecimal, java.util.List
package netlink.fare;

import java.math.BigDecimal;
import java.util.List;

public record FareBreakdown(List<BigDecimal> legFares, List<Boolean> covered, BigDecimal total) {

    public FareBreakdown {
        if (legFares == null || covered == null || total == null) {
            throw new IllegalArgumentException("a fare breakdown needs leg fares, covered flags and a total");
        }
        if (legFares.size() != covered.size()) {
            throw new IllegalArgumentException("every leg needs exactly one covered flag (fares="
                    + legFares.size() + ", flags=" + covered.size() + ")");
        }
        for (BigDecimal fare : legFares) {
            if (fare == null || fare.signum() < 0) {
                throw new IllegalArgumentException("leg fares must be non-negative, got " + fare);
            }
        }
        legFares = List.copyOf(legFares);
        covered = List.copyOf(covered);
    }

    public int legCount() {
        return legFares.size();
    }

    public BigDecimal legFare(int index) {
        return legFares.get(index);
    }

    public boolean isCovered(int index) {
        return covered.get(index);
    }

    public boolean hasCoveredLeg() {
        return covered.contains(Boolean.TRUE);
    }
}
