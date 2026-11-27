// Role: Enumerates travel pass products with validity, price and mode scope.
// Inputs: Nothing; fixed constants from context.md 5.5.
// Output: Validity days, INR price and metro-only scope for pass purchase and coverage checks.
// Threats: Wrong validity boundary (inclusive last day), MONTHLY_METRO wrongly covering Bus/Tram, price drift.
// Stack: java.lang.Enum, java.math.BigDecimal
package netlink.model;

import java.math.BigDecimal;

public enum PassType {

    DAY(1, "100.00", false),
    WEEKLY(7, "500.00", false),
    MONTHLY(30, "1500.00", false),
    MONTHLY_METRO(30, "1000.00", true);

    private final int validityDays;
    private final BigDecimal price;
    private final boolean metroOnly;

    PassType(int validityDays, String price, boolean metroOnly) {
        this.validityDays = validityDays;
        this.price = new BigDecimal(price);
        this.metroOnly = metroOnly;
    }

    public int getValidityDays() {
        return validityDays;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public boolean isMetroOnly() {
        return metroOnly;
    }
}
