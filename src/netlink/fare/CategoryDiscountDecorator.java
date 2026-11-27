// Role: Applies the passenger category concession (student 25%, senior 40%, child free) to the adjusted fare.
// Inputs: Inner FareStrategy and the PassengerCategory of the traveller.
// Output: Unrounded discounted fare (a child ride yields exactly zero).
// Threats: Null category, discount applied before the time multiplier, early rounding, negative remainder.
// Stack: java.math.BigDecimal, netlink.model.PassengerCategory, netlink.model.Leg
package netlink.fare;

import java.math.BigDecimal;

import netlink.model.Leg;
import netlink.model.PassengerCategory;

public final class CategoryDiscountDecorator extends FareDecorator {

    private final PassengerCategory category;

    public CategoryDiscountDecorator(FareStrategy delegate, PassengerCategory category) {
        super(delegate);
        if (category == null) {
            throw new IllegalArgumentException("passenger category must not be null");
        }
        this.category = category;
    }

    public PassengerCategory getCategory() {
        return category;
    }

    @Override
    protected BigDecimal adjust(BigDecimal innerFare, Leg leg) {
        return innerFare.multiply(category.getDiscountMultiplier());
    }
}
