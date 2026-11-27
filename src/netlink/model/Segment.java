// Role: A direct link between two adjacent stops on one route.
// Inputs: from Stop, to Stop, distanceKm (BigDecimal, positive), travelMinutes (non-negative).
// Output: Immutable segment used for fare distance and travel-time search.
// Threats: Zero/negative distance, self-loop segment, float drift if double is used, null stops.
// Stack: java.math.BigDecimal, java.util.Objects, netlink.exception.ValidationException
package netlink.model;

import java.math.BigDecimal;
import java.util.Objects;

import netlink.exception.ValidationException;

public final class Segment {

    private final Stop from;
    private final Stop to;
    private final BigDecimal distanceKm;
    private final int travelMinutes;

    public Segment(Stop from, Stop to, BigDecimal distanceKm, int travelMinutes) throws ValidationException {
        this.from = Validation.requireNonNull(from, "segment from stop");
        this.to = Validation.requireNonNull(to, "segment to stop");
        if (this.from.equals(this.to)) {
            throw new ValidationException("segment must join two different stops, got " + from.getId());
        }
        this.distanceKm = Validation.requirePositive(distanceKm, "segment distanceKm");
        this.travelMinutes = Validation.requireNonNegative(travelMinutes, "segment travelMinutes");
    }

    public Stop getFrom() {
        return from;
    }

    public Stop getTo() {
        return to;
    }

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public int getTravelMinutes() {
        return travelMinutes;
    }

    @Override
    public String toString() {
        return from.getName() + " -> " + to.getName() + " (" + distanceKm + " km, " + travelMinutes + " min)";
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Segment)) {
            return false;
        }
        Segment that = (Segment) other;
        return travelMinutes == that.travelMinutes
                && from.equals(that.from)
                && to.equals(that.to)
                && distanceKm.compareTo(that.distanceKm) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(from, to, distanceKm.stripTrailingZeros(), travelMinutes);
    }
}
