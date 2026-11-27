// Role: Verifies Dijkstra route search, transfer penalty, alternatives, planning and error cases.
// Inputs: Seed network from context.md section 6 plus a small custom graph, with fixed 06:00 departures.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Numeral drift versus context.md, tie-break errors, duplicate alternatives, wrong exception types.
// Stack: java.time.LocalDateTime, java.util.List, java.util.LinkedHashSet, java.util.Set, netlink.network.RouteSearchService, netlink.network.DistanceCostEstimator, netlink.network.SearchCriteria, netlink.network.NetworkGraph, netlink.persistence.SeedData, netlink.model.Journey, netlink.model.Leg, netlink.model.Stop, netlink.exception.ValidationException, netlink.exception.InvalidRouteException, netlink.test.Assert, netlink.test.TestRunner
package netlink.test;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import netlink.exception.InvalidRouteException;
import netlink.exception.ValidationException;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Stop;
import netlink.network.DistanceCostEstimator;
import netlink.network.NetworkGraph;
import netlink.network.RouteSearchService;
import netlink.network.SearchCriteria;
import netlink.persistence.SeedData;

public final class RouteSearchTests {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 6, 0);

    private RouteSearchTests() {
    }

    private static RouteSearchService service() throws Exception {
        return new RouteSearchService(SeedData.buildNetwork(), new DistanceCostEstimator());
    }

    public static void run() {
        TestRunner.check("Airport to Stadium FASTEST: 43 transfer-adjusted minutes, 1 transfer", () -> {
            List<Journey> journeys = service().search("AIRPORT", "STADIUM", SearchCriteria.FASTEST, START);
            Assert.assertTrue(!journeys.isEmpty(), "a journey must be found");
            Journey best = journeys.get(0);
            Assert.assertEquals(43, best.getTravelMinutes(), "travel minutes incl. one 5 min penalty");
            Assert.assertEquals(1, best.getTransfers(), "transfers");
            Assert.assertEquals(2, best.getLegs().size(), "legs");
            int legMinutes = 0;
            for (Leg leg : best.getLegs()) {
                legMinutes += leg.getTravelMinutes();
            }
            Assert.assertEquals(38, legMinutes, "raw in-vehicle minutes");
            Assert.assertEquals("CENTRAL", best.getLegs().get(0).getAlightingStop().getId(),
                    "transfer point");
            Assert.assertEquals("CENTRAL", best.getLegs().get(1).getBoardingStop().getId(),
                    "transfer point boarding");
        });

        TestRunner.check("Greenfield to Harbor FASTEST: 57 minutes, tie-break prefers fewer transfers", () -> {
            Journey best = service().search("GREENFIELD", "HARBOR", SearchCriteria.FASTEST, START).get(0);
            Assert.assertEquals(57, best.getTravelMinutes(), "travel minutes");
            Assert.assertEquals(1, best.getTransfers(), "one transfer beats a longer 2-transfer path");
        });

        TestRunner.check("FEWEST_TRANSFERS returns a zero-transfer Airport to Harbor ride", () -> {
            Journey best = service().search("AIRPORT", "HARBOR", SearchCriteria.FEWEST_TRANSFERS, START).get(0);
            Assert.assertEquals(0, best.getTransfers(), "direct Red Line");
            Assert.assertEquals(36, best.getTravelMinutes(), "Airport-Harbor on the Red Line");
        });

        TestRunner.check("CHEAPEST returns a valid journey on seed data", () -> {
            Journey best = service().search("AIRPORT", "STADIUM", SearchCriteria.CHEAPEST, START).get(0);
            Assert.assertTrue(best.getLegs().size() >= 2, "Airport to Stadium needs two legs");
            assertContinuous(best);
            for (Leg leg : best.getLegs()) {
                Assert.assertTrue(leg.getDistanceKm().signum() > 0, "positive leg distance");
            }
        });

        TestRunner.check("Alternatives are distinct, best first, at most 2 extras", () -> {
            List<Journey> journeys = service().search("MARKET", "UNIVERSITY", SearchCriteria.FASTEST, START);
            Assert.assertTrue(journeys.size() >= 1, "best journey");
            Assert.assertTrue(journeys.size() <= 3, "best plus at most 2 alternatives, got " + journeys.size());
            Set<String> signatures = new LinkedHashSet<>();
            for (Journey journey : journeys) {
                signatures.add(signature(journey));
                assertContinuous(journey);
            }
            Assert.assertEquals(journeys.size(), signatures.size(), "alternatives must be distinct");
        });

        TestRunner.check("Isolated stop returns an empty list, not an exception", () -> {
            NetworkGraph graph = new NetworkGraph();
            graph.addStop(new Stop("A", "Alpha"));
            graph.addStop(new Stop("B", "Beta"));
            RouteSearchService isolated = new RouteSearchService(graph, new DistanceCostEstimator());
            Assert.assertEquals(0, isolated.search("A", "B", SearchCriteria.FASTEST, START).size(),
                    "no path means empty result");
        });

        TestRunner.check("Same origin and destination throws ValidationException", () -> {
            Assert.assertThrows(ValidationException.class,
                    () -> service().search("CENTRAL", "CENTRAL", SearchCriteria.FASTEST, START),
                    "same stop");
        });

        TestRunner.check("Unknown stop throws InvalidRouteException", () -> {
            Assert.assertThrows(InvalidRouteException.class,
                    () -> service().search("CENTRAL", "ATLANTIS", SearchCriteria.FASTEST, START),
                    "unknown destination");
            Assert.assertThrows(InvalidRouteException.class,
                    () -> service().search("ATLANTIS", "CENTRAL", SearchCriteria.FASTEST, START),
                    "unknown origin");
        });

        TestRunner.check("Legs chain at shared stops and waiting time is counted", () -> {
            Journey best = service().search("AIRPORT", "STADIUM", SearchCriteria.FASTEST, START).get(0);
            List<Leg> legs = best.getLegs();
            for (int i = 1; i < legs.size(); i++) {
                Assert.assertEquals(legs.get(i - 1).getAlightingStop(), legs.get(i).getBoardingStop(),
                        "leg " + i + " must board where leg " + (i - 1) + " alights");
                LocalDateTime arrival = legs.get(i - 1).getDeparture()
                        .plusMinutes(legs.get(i - 1).getTravelMinutes());
                Assert.assertTrue(!legs.get(i).getDeparture().isBefore(arrival),
                        "leg " + i + " departs before the previous leg arrives");
            }
            Assert.assertEquals(legs.get(0).getDeparture(), START, "first leg departs at the requested time");
            Assert.assertEquals(8, best.getWaitingMinutes(), "wait at Central for the next Blue Line train");
            Assert.assertEquals(best.getTravelMinutes() + best.getWaitingMinutes(), best.getTotalMinutes(),
                    "total minutes include waiting");
            Assert.assertEquals(5, best.getTransferPenaltyMinutes(), "penalty applied exactly once");
        });
    }

    private static void assertContinuous(Journey journey) {
        List<Leg> legs = journey.getLegs();
        Assert.assertTrue(legs.size() >= 1, "journey has legs");
        for (int i = 1; i < legs.size(); i++) {
            Assert.assertEquals(legs.get(i - 1).getAlightingStop(), legs.get(i).getBoardingStop(),
                    "legs must chain at shared stops");
        }
        Assert.assertEquals(journey.getLegs().size() - 1, journey.getTransfers(), "transfer count");
    }

    private static String signature(Journey journey) {
        StringBuilder builder = new StringBuilder();
        for (Leg leg : journey.getLegs()) {
            builder.append(leg.getRoute().getId()).append(':')
                    .append(leg.getBoardingStop().getId()).append('>')
                    .append(leg.getAlightingStop().getId()).append(';');
        }
        return builder.toString();
    }
}
