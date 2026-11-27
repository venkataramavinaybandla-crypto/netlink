// Role: Search submenu: journey search, next departures at a stop, and the route list.
// Inputs: Menu context, numbered stop/route choices, criteria, start time and the selected passenger.
// Output: Journey options table (fare or "Rs --" or "covered by pass") handed to the booking flow.
// Threats: Wrong option indexing, fares shown without a passenger, empty results, timezone drift.
// Stack: java.time.LocalDateTime, java.time.format.DateTimeFormatter, java.util.ArrayList, java.util.List, netlink.fare.FareBreakdown, netlink.model.Journey, netlink.model.Leg, netlink.model.Passenger, netlink.model.Route, netlink.model.Stop, netlink.network.SearchCriteria, netlink.service.ServiceRegistry, netlink.ui.TableFormatter, netlink.ui.ConsoleIO, netlink.ui.Menu
package netlink.ui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import netlink.fare.FareBreakdown;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.Route;
import netlink.model.Stop;
import netlink.network.SearchCriteria;
import netlink.service.ServiceRegistry;

public final class SearchMenu {

    private static final DateTimeFormatter CLOCK_TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final Menu menu;
    private final ServiceRegistry registry;
    private final ConsoleIO io;
    private final BookingMenu bookingMenu;

    public SearchMenu(Menu menu) {
        this.menu = menu;
        this.registry = menu.registry();
        this.io = menu.io();
        this.bookingMenu = new BookingMenu(menu);
    }

    public void run() {
        while (true) {
            io.println();
            io.println("Search and Schedules");
            io.println("1 Search journeys");
            io.println("2 Next departures");
            io.println("3 Route list");
            io.println("0 Back");
            int choice = io.readInt("Choice: ", 0, 3);
            if (choice == 0) {
                return;
            }
            switch (choice) {
                case 1:
                    Menu.guard(io, this::searchAndBook);
                    break;
                case 2:
                    Menu.guard(io, this::nextDepartures);
                    break;
                case 3:
                    Menu.guard(io, this::routes);
                    break;
                default:
                    break;
            }
        }
    }

    /** Search, print up to three options, then hand them to the booking flow. */
    public void searchAndBook() throws Exception {
        List<Stop> stops = new ArrayList<>(registry.graph().getStops());
        List<List<String>> stopRows = new ArrayList<>();
        for (int index = 0; index < stops.size(); index++) {
            stopRows.add(List.of(Integer.toString(index + 1), stops.get(index).getId(),
                    stops.get(index).getName()));
        }
        io.println(TableFormatter.format(List.of("No", "Id", "Stop"), stopRows).stripTrailing());

        int origin = io.readInt("Origin number: ", 1, stops.size());
        int destination = io.readInt("Destination number: ", 1, stops.size());
        if (origin == destination) {
            io.println("Origin and destination must differ.");
            return;
        }
        int criteriaChoice = io.readInt(
                "Criteria (1 Fastest, 2 Cheapest, 3 Fewest transfers): ", 1, 3);
        SearchCriteria criteria = switch (criteriaChoice) {
            case 1 -> SearchCriteria.FASTEST;
            case 2 -> SearchCriteria.CHEAPEST;
            default -> SearchCriteria.FEWEST_TRANSFERS;
        };
        LocalDateTime departure = io.readDateTime("Start date/time (yyyy-MM-dd HH:mm)",
                LocalDateTime.now(menu.clock()));

        List<Journey> journeys = registry.search(stops.get(origin - 1).getId(),
                stops.get(destination - 1).getId(), criteria, departure);
        if (journeys.isEmpty()) {
            io.println("No route found");
            return;
        }
        printOptions(journeys);
        bookingMenu.chooseAndBook(journeys);
    }

    private void printOptions(List<Journey> journeys) throws Exception {
        Passenger passenger = menu.selected();
        List<List<String>> rows = new ArrayList<>();
        for (int index = 0; index < journeys.size(); index++) {
            Journey journey = journeys.get(index);
            List<Leg> legs = journey.getLegs();
            Leg first = legs.get(0);
            Leg last = legs.get(legs.size() - 1);
            LocalDateTime arrival = last.getDeparture().plusMinutes(last.getTravelMinutes());
            StringBuilder names = new StringBuilder();
            for (Leg leg : legs) {
                if (names.length() > 0) {
                    names.append(" > ");
                }
                names.append(leg.getRoute().getName());
            }
            rows.add(List.of(Integer.toString(index + 1), Integer.toString(legs.size()),
                    names.toString(), CLOCK_TIME.format(first.getDeparture()),
                    CLOCK_TIME.format(arrival), Integer.toString(journey.getTotalMinutes()),
                    Integer.toString(journey.getTransfers()), fareText(journey, passenger)));
        }
        io.println(TableFormatter.format(List.of("Option", "Legs", "Routes", "Depart",
                "Arrive", "Minutes", "Transfers", "Fare"), rows).stripTrailing());
    }

    private String fareText(Journey journey, Passenger passenger) throws Exception {
        if (passenger == null) {
            return "Rs --";
        }
        FareBreakdown breakdown = registry.fareCalculator().fare(journey, passenger);
        int covered = 0;
        for (int index = 0; index < breakdown.legCount(); index++) {
            if (breakdown.isCovered(index)) {
                covered++;
            }
        }
        if (covered == breakdown.legCount()) {
            return "covered by pass";
        }
        return TableFormatter.money(breakdown.total());
    }

    private void nextDepartures() throws Exception {
        List<Route> routes = new ArrayList<>(registry.graph().getRoutes());
        List<List<String>> routeRows = new ArrayList<>();
        for (int index = 0; index < routes.size(); index++) {
            routeRows.add(List.of(Integer.toString(index + 1), routes.get(index).getId(),
                    routes.get(index).getName()));
        }
        io.println(TableFormatter.format(List.of("No", "Id", "Route"), routeRows).stripTrailing());
        int routeNumber = io.readInt("Route number: ", 1, routes.size());

        List<Stop> stops = new ArrayList<>(registry.graph().getStops());
        List<List<String>> stopRows = new ArrayList<>();
        for (int index = 0; index < stops.size(); index++) {
            stopRows.add(List.of(Integer.toString(index + 1), stops.get(index).getName()));
        }
        io.println(TableFormatter.format(List.of("No", "Stop"), stopRows).stripTrailing());
        int stopNumber = io.readInt("Stop number: ", 1, stops.size());

        LocalDateTime from = io.readDateTime("Departures after (yyyy-MM-dd HH:mm)",
                LocalDateTime.now(menu.clock()));
        var departures = registry.scheduleService().nextDepartures(routes.get(routeNumber - 1),
                stops.get(stopNumber - 1), from.toLocalDate(), from.toLocalTime(), 5);
        if (departures.isEmpty()) {
            io.println("No departures left today.");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (var departure : departures) {
            rows.add(List.of(departure.format(CLOCK_TIME)));
        }
        io.println(TableFormatter.format(List.of("Departure"), rows).stripTrailing());
    }

    private void routes() {
        List<List<String>> rows = new ArrayList<>();
        for (Route route : registry.graph().getRoutes()) {
            rows.add(List.of(route.getId(), route.getName(), route.getMode().getDisplayName(),
                    Integer.toString(route.getStops().size())));
        }
        io.println(TableFormatter.format(List.of("Id", "Route", "Mode", "Stops"), rows)
                .stripTrailing());
    }
}
