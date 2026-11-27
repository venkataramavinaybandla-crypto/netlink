// Role: Ticket submenu: list the passenger's tickets, view one, or cancel one with a refund.
// Inputs: Menu context, ticket numbers from the listed order and confirmation answers.
// Output: Ticket tables, a ticket detail view, and cancellations with refund and wallet balance.
// Threats: Cancelling another passenger's ticket, double cancel messages, hidden refund amounts.
// Stack: java.time.LocalDateTime, java.time.format.DateTimeFormatter, java.util.ArrayList, java.util.List, netlink.model.Leg, netlink.model.Passenger, netlink.model.Ticket, netlink.service.ServiceRegistry, netlink.ui.TableFormatter, netlink.ui.ConsoleIO, netlink.ui.Menu
package netlink.ui;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.Ticket;
import netlink.service.ServiceRegistry;

public final class TicketMenu {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Menu menu;
    private final ServiceRegistry registry;
    private final ConsoleIO io;

    public TicketMenu(Menu menu) {
        this.menu = menu;
        this.registry = menu.registry();
        this.io = menu.io();
    }

    public void run() {
        while (true) {
            io.println();
            io.println("My Tickets");
            io.println("1 List tickets");
            io.println("2 Cancel a ticket");
            io.println("3 View a ticket");
            io.println("0 Back");
            int choice = io.readInt("Choice: ", 0, 3);
            if (choice == 0) {
                return;
            }
            switch (choice) {
                case 1:
                    Menu.guard(io, this::list);
                    break;
                case 2:
                    Menu.guard(io, this::cancel);
                    break;
                case 3:
                    Menu.guard(io, this::view);
                    break;
                default:
                    break;
            }
        }
    }

    private List<Ticket> ticketsOf(Passenger passenger) {
        return registry.ticketsFor(passenger.getId());
    }

    private void list() throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (Ticket ticket : ticketsOf(passenger)) {
            rows.add(List.of(ticket.getId(), routeSummary(ticket),
                    STAMP.format(ticket.getLegs().get(0).getDeparture()),
                    TableFormatter.money(ticket.getTotalPaid()), ticket.getStatus().name()));
        }
        io.println(TableFormatter.format(List.of("Ticket", "Route", "First departure", "Paid",
                "Status"), rows).stripTrailing());
    }

    private void cancel() throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        List<Ticket> tickets = ticketsOf(passenger);
        if (tickets.isEmpty()) {
            io.println("No tickets to cancel.");
            return;
        }
        listTickets(tickets);
        int number = io.readInt("Ticket number to cancel (0 to cancel): ", 0, tickets.size());
        if (number == 0) {
            return;
        }
        Ticket ticket = tickets.get(number - 1);
        String confirm = io.readChoice("Confirm cancellation (y/n): ", "y", "n");
        if (!confirm.equals("y")) {
            io.println("Cancellation abandoned.");
            return;
        }
        Ticket cancelled = registry.cancel(ticket.getId(), passenger.getId());
        io.println("Cancelled " + cancelled.getId() + " with a refund of "
                + TableFormatter.money(cancelled.getRefundAmount()) + ".");
        io.println("Wallet balance: " + TableFormatter.money(passenger.getWallet().balance()));
    }

    private void view() throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        List<Ticket> tickets = ticketsOf(passenger);
        if (tickets.isEmpty()) {
            io.println("No tickets yet.");
            return;
        }
        listTickets(tickets);
        int number = io.readInt("Ticket number to view (0 to cancel): ", 0, tickets.size());
        if (number == 0) {
            return;
        }
        Ticket ticket = tickets.get(number - 1);
        io.println("Ticket " + ticket.getId() + " (" + ticket.getStatus() + "), booked "
                + STAMP.format(ticket.getBookedAt()));
        for (int index = 0; index < ticket.getLegs().size(); index++) {
            Leg leg = ticket.getLegs().get(index);
            Integer seat = ticket.getAllocations().get(index).getSeatNumber();
            io.println("Leg " + (index + 1) + ": " + leg.getRoute().getName() + " "
                    + leg.getBoardingStop().getName() + " > " + leg.getAlightingStop().getName()
                    + " dep " + STAMP.format(leg.getDeparture())
                    + " seat " + (seat == null ? "counted" : seat.toString())
                    + " fare " + TableFormatter.money(ticket.getPaidFares().get(index)));
        }
        io.println("Total paid: " + TableFormatter.money(ticket.getTotalPaid())
                + ", reference " + ticket.getPaymentReference()
                + ", refund " + TableFormatter.money(ticket.getRefundAmount()));
    }

    private void listTickets(List<Ticket> tickets) {
        List<List<String>> rows = new ArrayList<>();
        for (int index = 0; index < tickets.size(); index++) {
            Ticket ticket = tickets.get(index);
            rows.add(List.of(Integer.toString(index + 1), ticket.getId(), routeSummary(ticket),
                    ticket.getStatus().name()));
        }
        io.println(TableFormatter.format(List.of("No", "Ticket", "Route", "Status"), rows)
                .stripTrailing());
    }

    private static String routeSummary(Ticket ticket) {
        StringBuilder summary = new StringBuilder();
        for (Leg leg : ticket.getLegs()) {
            if (summary.length() > 0) {
                summary.append(" + ");
            }
            summary.append(leg.getRoute().getName());
        }
        return summary.toString();
    }
}
