// Role: Ranks candidate Journeys by exact FareCalculator total, then minutes, then transfers.
// Inputs: A FareCalculator, a PassengerCategory, and the candidate Journey list.
// Output: A new List sorted cheapest first (best plus alternatives), never mutating the input.
// Threats: Comparing BigDecimal with equals, unstable ties, pricing error hiding a cheaper journey, null list.
// Stack: java.math.BigDecimal, java.util.ArrayList, java.util.Comparator, java.util.List, netlink.model.Journey, netlink.model.PassengerCategory, netlink.exception.ValidationException
package netlink.fare;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import netlink.exception.ValidationException;
import netlink.model.Journey;
import netlink.model.PassengerCategory;

public final class CheapestRanker {

    private final FareCalculator calculator;
    private final PassengerCategory category;

    public CheapestRanker(FareCalculator calculator) {
        this(calculator, PassengerCategory.ADULT);
    }

    public CheapestRanker(FareCalculator calculator, PassengerCategory category) {
        if (calculator == null || category == null) {
            throw new IllegalArgumentException("a cheapest ranker needs a fare calculator and a category");
        }
        this.calculator = calculator;
        this.category = category;
    }

    /** Cheapest exact fare first; ties break on fewer total minutes, then fewer transfers. */
    public List<Journey> rank(List<Journey> journeys) throws ValidationException {
        if (journeys == null) {
            throw new ValidationException("journeys to rank must not be null");
        }
        List<Priced> priced = new ArrayList<>(journeys.size());
        for (Journey journey : journeys) {
            if (journey == null) {
                throw new ValidationException("journeys to rank must not contain null");
            }
            priced.add(new Priced(journey, calculator.fareTotal(journey, category)));
        }
        priced.sort(Comparator.comparing((Priced entry) -> entry.fare)
                .thenComparingInt(entry -> entry.journey.getTotalMinutes())
                .thenComparingInt(entry -> entry.journey.getTransfers()));
        List<Journey> ranked = new ArrayList<>(priced.size());
        for (Priced entry : priced) {
            ranked.add(entry.journey);
        }
        return List.copyOf(ranked);
    }

    /** Pairs a journey with its exact fare so the comparator never re-prices. */
    private static final class Priced {

        private final Journey journey;
        private final BigDecimal fare;

        private Priced(Journey journey, BigDecimal fare) {
            this.journey = journey;
            this.fare = fare;
        }
    }
}
