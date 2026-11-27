// Role: Turns chosen journeys into tickets: breakdown, payment method, confirmation, receipt.
// Inputs: Menu context, the option list from the search, the selected passenger and console answers.
// Output: A fare breakdown table, a booking receipt or a friendly failure message.
// Threats: Booking without a passenger, booking an option that no longer exists, echoing card data.
// Stack: java.time.format.DateTimeFormatter, java.util.ArrayList, java.util.List, netlink.fare.FareBreakdown, netlink.model.Journey, netlink.model.Leg, netlink.model.Passenger, netlink.model.PaymentType, netlink.model.Ticket, netlink.service.ServiceRegistry, netlink.ui.ConsoleIO, netlink.ui.Menu, netlink.ui.TableFormatter
package netlink.ui;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import netlink.fare.FareBreakdown;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.Ticket;
import netlink.service.ServiceRegistry;

public final class BookingMenu {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Menu menu;
    private final ServiceRegistry registry;
    private final ConsoleIO io;

    public BookingMenu(Menu menu) {
        this.menu = menu;
        this.registry = menu.registry();
        this.io = menu.io();
    }

    public void chooseAndBook(List<Journey> journeys) throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        int option = io.readInt("Option to book (0 to cancel): ", 0, journeys.size());
        if (option == 0) {
            io.println("Booking cancelled.");
            return;
        }
        Journey journey = journeys.get(option - 1);
        FareBreakdown breakdown = registry.fareCalculator().fare(journey, passenger);
        List<List<String>> rows = new ArrayList<>();
        for (int index = 0; index < journey.getLegs().size(); index++) {
            Leg leg = journey.getLegs().get(index);
            rows.add(List.of(Integer.toString(index + 1), leg.getRoute().getName(),
                    leg.getBoardingStop().getName() + " > " + leg.getAlightingStop().getName(),
                    STAMP.format(leg.getDeparture()),
                    breakdown.isCovered(index) ? "covered by pass"
                            : TableFormatter.money(breakdown.legFare(index))));
        }
        io.println(TableFormatter.format(List.of("Leg", "Route", "Stops", "Departure", "Fare"),
                rows).stripTrailing());
        io.println("Total: " + TableFormatter.money(breakdown.total()));
        io.println("Payment method: " + paymentText(passenger));

        String confirm = io.readChoice("Confirm booking (y/n): ", "y", "n");
        if (!confirm.equals("y")) {
            io.println("Booking cancelled.");
            return;
        }
        Ticket ticket = registry.book(passenger, journey);
        printReceipt(ticket, passenger);
    }

    private String paymentText(Passenger passenger) {
        var type = registry.payments().savedType(passenger.getId());
        String upiId = registry.payments().savedUpiId(passenger.getId());
        return upiId.isEmpty() ? type.name() : type.name() + " (" + upiId + ")";
    }

    private void printReceipt(Ticket ticket, Passenger passenger) {
        io.println();
        io.println("Ticket " + ticket.getId() + " confirmed.");
        for (int index = 0; index < ticket.getLegs().size(); index++) {
            Leg leg = ticket.getLegs().get(index);
            Integer seat = ticket.getAllocations().get(index).getSeatNumber();
            io.println("Leg " + (index + 1) + ": " + leg.getRoute().getName() + " "
                    + leg.getBoardingStop().getName() + " > " + leg.getAlightingStop().getName()
                    + " dep " + STAMP.format(leg.getDeparture())
                    + " seat " + (seat == null ? "counted" : seat.toString()));
        }
        io.println("Total paid: " + TableFormatter.money(ticket.getTotalPaid()));
        io.println("Payment reference: " + ticket.getPaymentReference());
        io.println("Wallet balance: " + TableFormatter.money(passenger.getWallet().balance()));
    }
}
