// Role: An immutable multi-leg trip with transfers, travel time, waiting time and totals.
// Inputs: Ordered legs and the real waiting minutes accumulated while planning.
// Output: Transfers, travel minutes (legs plus 5 min per route change), waiting and total minutes.
// Threats: Empty leg list, summed time contradicting legs, double-counted transfer penalties, mutable lists.
// Stack: java.util.List, java.util.ArrayList, netlink.exception.ValidationException
package netlink.model;

import java.util.ArrayList;
import java.util.List;

import netlink.exception.ValidationException;

public final class Journey {

    /** Minutes added per route change in the search and in the reported travel time. */
    public static final int TRANSFER_PENALTY_MINUTES = 5;

    private final List<Leg> legs;
    private final int transfers;
    private final int travelMinutes;
    private final int waitingMinutes;
    private final int totalMinutes;

    public Journey(List<Leg> legs, int waitingMinutes) throws ValidationException {
        if (legs == null || legs.isEmpty()) {
            throw new ValidationException("a journey needs at least one leg");
        }
        List<Leg> copy = new ArrayList<>(legs);
        for (Leg leg : copy) {
            if (leg == null) {
                throw new ValidationException("journey legs must not be null");
            }
        }
        this.legs = List.copyOf(copy);
        this.transfers = copy.size() - 1;
        int legMinutes = 0;
        for (Leg leg : copy) {
            legMinutes += leg.getTravelMinutes();
        }
        this.travelMinutes = legMinutes + transfers * TRANSFER_PENALTY_MINUTES;
        this.waitingMinutes = Validation.requireNonNegative(waitingMinutes, "journey waitingMinutes");
        this.totalMinutes = travelMinutes + waitingMinutes;
    }

    public List<Leg> getLegs() {
        return legs;
    }

    public int getTransfers() {
        return transfers;
    }

    /** In-system minutes: summed leg travel time plus one 5-minute penalty per route change. */
    public int getTravelMinutes() {
        return travelMinutes;
    }

    /** Real minutes spent waiting at stops for the next scheduled departure. */
    public int getWaitingMinutes() {
        return waitingMinutes;
    }

    /** Travel minutes plus waiting time: real elapsed time from boarding the first leg to alighting the last. */
    public int getTotalMinutes() {
        return totalMinutes;
    }

    public Stop getOrigin() {
        return legs.get(0).getBoardingStop();
    }

    public Stop getDestination() {
        return legs.get(legs.size() - 1).getAlightingStop();
    }

    public int getTransferPenaltyMinutes() {
        return transfers * TRANSFER_PENALTY_MINUTES;
    }

    @Override
    public String toString() {
        return "Journey[" + getOrigin().getName() + " -> " + getDestination().getName()
                + ", legs=" + legs.size() + ", travel=" + travelMinutes + "min, wait=" + waitingMinutes
                + "min, total=" + totalMinutes + "min]";
    }
}
