// Role: One ride on one route between a boarding and an alighting stop.
// Inputs: Route, boarding Stop, alighting Stop, distanceKm (BigDecimal), travelMinutes, departure LocalDateTime.
// Output: Immutable leg used to build a Journey and later priced by a FareStrategy.
// Threats: Boarding and alighting the same stop, negative distance/minutes, null departure, double/float distance.
// Stack: java.math.BigDecimal, java.time.LocalDateTime, java.util.Objects, netlink.exception.ValidationException
package netlink.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import netlink.exception.ValidationException;

public final class Leg {

    private final Route route;
    private final Stop boardingStop;
    private final Stop alightingStop;
    private final BigDecimal distanceKm;
    private final int travelMinutes;
    private final LocalDateTime departure;

    public Leg(Route route, Stop boardingStop, Stop alightingStop, BigDecimal distanceKm, int travelMinutes,
            LocalDateTime departure) throws ValidationException {
        this.route = Validation.requireNonNull(route, "leg route");
        this.boardingStop = Validation.requireNonNull(boardingStop, "leg boarding stop");
        this.alightingStop = Validation.requireNonNull(alightingStop, "leg alighting stop");
        if (this.boardingStop.equals(this.alightingStop)) {
            throw new ValidationException("leg must end at a different stop than it boards at: "
                    + boardingStop.getId());
        }
        this.distanceKm = Validation.requirePositive(distanceKm, "leg distanceKm");
        this.travelMinutes = Validation.requireNonNegative(travelMinutes, "leg travelMinutes");
        this.departure = Validation.requireNonNull(departure, "leg departure");
    }

    public Route getRoute() {
        return route;
    }

    public Stop getBoardingStop() {
        return boardingStop;
    }

    public Stop getAlightingStop() {
        return alightingStop;
    }

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public int getTravelMinutes() {
        return travelMinutes;
    }

    public LocalDateTime getDeparture() {
        return departure;
    }

    public TransportMode getMode() {
        return route.getMode();
    }

    @Override
    public String toString() {
        return route.getName() + ": " + boardingStop.getName() + " -> " + alightingStop.getName()
                + " (" + distanceKm + " km, " + travelMinutes + " min, dep " + departure + ")";
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Leg)) {
            return false;
        }
        Leg that = (Leg) other;
        return travelMinutes == that.travelMinutes
                && route.getId().equals(that.route.getId())
                && boardingStop.equals(that.boardingStop)
                && alightingStop.equals(that.alightingStop)
                && distanceKm.compareTo(that.distanceKm) == 0
                && departure.equals(that.departure);
    }

    @Override
    public int hashCode() {
        return Objects.hash(route.getId(), boardingStop, alightingStop, distanceKm.stripTrailingZeros(),
                travelMinutes, departure);
    }
}
