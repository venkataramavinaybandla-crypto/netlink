// Role: Abstract decorator that wraps a FareStrategy and adjusts the unrounded fare it returns.
// Inputs: A delegate FareStrategy plus the Leg being priced.
// Output: The delegate fare transformed by the concrete decorator, still unrounded.
// Threats: Null delegate, double application of the same multiplier, rounding inside a decorator, cycles.
// Stack: java.math.BigDecimal, netlink.model.Leg
package netlink.fare;

import java.math.BigDecimal;

import netlink.model.Leg;

public abstract class FareDecorator implements FareStrategy {

    private final FareStrategy delegate;

    protected FareDecorator(FareStrategy delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("a fare decorator needs an inner strategy");
        }
        this.delegate = delegate;
    }

    protected final FareStrategy getDelegate() {
        return delegate;
    }

    @Override
    public final BigDecimal fare(Leg leg) {
        BigDecimal inner = delegate.fare(leg);
        if (inner == null) {
            throw new IllegalStateException("inner fare strategy returned null for " + leg);
        }
        return adjust(inner, leg);
    }

    /** Applies this decorator's multiplier or discount to the unrounded inner fare. */
    protected abstract BigDecimal adjust(BigDecimal innerFare, Leg leg);
}
