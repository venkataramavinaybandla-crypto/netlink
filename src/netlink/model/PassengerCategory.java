// Role: Enumerates passenger categories and their fare concession percentages.
// Inputs: Nothing; fixed constants ADULT 0, STUDENT 25, SENIOR 40, CHILD 100 percent off.
// Output: discountPercent() and discountMultiplier() used by the fare decorator chain.
// Threats: Percentage applied before time-of-day adjustment, multiplier scale drift, negative fares.
// Stack: java.lang.Enum, java.math.BigDecimal
package netlink.model;

import java.math.BigDecimal;

public enum PassengerCategory {

    ADULT(0),
    STUDENT(25),
    SENIOR(40),
    CHILD(100);

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final int discountPercent;

    PassengerCategory(int discountPercent) {
        this.discountPercent = discountPercent;
    }

    public int getDiscountPercent() {
        return discountPercent;
    }

    /** Fraction of the fare still payable: 1.00 for adult, 0.00 for a free child ride. */
    public BigDecimal getDiscountMultiplier() {
        return BigDecimal.valueOf(100L - discountPercent).divide(HUNDRED);
    }
}
