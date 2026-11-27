// Role: Main console loop: header with the selected passenger, six actions, guarded failures, flush on exit.
// Inputs: ServiceRegistry, ConsoleIO, Clock and the sub-menus.
// Output: Screen text and a closed (flushed) registry when the loop ends or input closes.
// Threats: Stack traces reaching the user, swallowed failures, unflushed state on EOF, lost selection.
// Stack: java.time.Clock, netlink.service.ServiceRegistry, netlink.exception.NetLinkException, netlink.exception.PersistenceException, netlink.model.Passenger, netlink.ui.ConsoleIO, netlink.ui.PassengerMenu, netlink.ui.SearchMenu, netlink.ui.TicketMenu, netlink.ui.PassMenu, netlink.ui.TableFormatter, netlink.ui.QuitSignal
package netlink.ui;

import java.time.Clock;

import netlink.exception.NetLinkException;
import netlink.exception.PersistenceException;
import netlink.model.Passenger;
import netlink.service.ServiceRegistry;

public final class Menu {

    /** Action that may throw a checked business failure. */
    interface Action {
        void run() throws Exception;
    }

    private final ServiceRegistry registry;
    private final ConsoleIO io;
    private final Clock clock;
    private final PassengerMenu passengerMenu;
    private final SearchMenu searchMenu;
    private final TicketMenu ticketMenu;
    private final PassMenu passMenu;
    private Passenger selected;

    public Menu(ServiceRegistry registry, ConsoleIO io, Clock clock) {
        if (registry == null || io == null || clock == null) {
            throw new IllegalArgumentException("a menu needs a registry, console and clock");
        }
        this.registry = registry;
        this.io = io;
        this.clock = clock;
        this.passengerMenu = new PassengerMenu(this);
        this.searchMenu = new SearchMenu(this);
        this.ticketMenu = new TicketMenu(this);
        this.passMenu = new PassMenu(this);
    }

    public void run() {
        try {
            while (true) {
                printHeader();
                io.println("1 Passenger");
                io.println("2 Search and Schedules");
                io.println("3 Book a Ticket");
                io.println("4 My Tickets and Cancel");
                io.println("5 Travel Passes");
                io.println("0 Exit");
                int choice = io.readInt("Choice: ", 0, 5);
                if (choice == 0) {
                    io.println("Goodbye.");
                    return;
                }
                switch (choice) {
                    case 1:
                        guard(io, passengerMenu::run);
                        break;
                    case 2:
                        guard(io, searchMenu::run);
                        break;
                    case 3:
                        guard(io, searchMenu::searchAndBook);
                        break;
                    case 4:
                        guard(io, ticketMenu::run);
                        break;
                    case 5:
                        guard(io, passMenu::run);
                        break;
                    default:
                        break;
                }
            }
        } finally {
            try {
                registry.close();
            } catch (PersistenceException failure) {
                io.println(failure.getMessage());
            }
        }
    }

    /** Single guard: business messages, a one-line unexpected error, and QuitSignal kept intact. */
    static void guard(ConsoleIO io, Action action) {
        try {
            action.run();
        } catch (QuitSignal quit) {
            throw quit;
        } catch (NetLinkException business) {
            io.println(business.getMessage());
        } catch (Exception unexpected) {
            String detail = unexpected.getMessage() == null
                    ? unexpected.getClass().getSimpleName() : unexpected.getMessage();
            io.println("Unexpected error: " + unexpected.getClass().getSimpleName() + ": " + detail);
        }
    }

    private void printHeader() {
        io.println();
        Passenger passenger = selected;
        if (passenger == null) {
            io.println("Selected passenger: none");
        } else {
            io.println("Selected passenger: " + passenger.getId() + " " + passenger.getName() + " ("
                    + passenger.getCategory() + ", wallet "
                    + TableFormatter.money(passenger.getWallet().balance()) + ")");
        }
    }

    public Passenger selected() {
        return selected;
    }

    void select(Passenger passenger) {
        this.selected = passenger;
    }

    ServiceRegistry registry() {
        return registry;
    }

    ConsoleIO io() {
        return io;
    }

    Clock clock() {
        return clock;
    }
}
