// Role: Passenger submenu: list, register, select by id, top up the wallet and choose a payment method.
// Inputs: Menu context (registry, ConsoleIO) and scripted console answers.
// Output: Passenger lists, confirmations, wallet balances and the masked payment method.
// Threats: Unknown ids accepted, unvalidated ages/categories, secrets echoed, missing passenger selection.
// Stack: java.math.BigDecimal, java.util.ArrayList, java.util.List, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.PaymentType, netlink.payment.PaymentMethod, netlink.service.ServiceRegistry, netlink.ui.TableFormatter, netlink.ui.ConsoleIO, netlink.ui.Menu
package netlink.ui;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.PaymentType;
import netlink.payment.PaymentMethod;
import netlink.service.ServiceRegistry;

public final class PassengerMenu {

    private final Menu menu;
    private final ServiceRegistry registry;
    private final ConsoleIO io;

    public PassengerMenu(Menu menu) {
        this.menu = menu;
        this.registry = menu.registry();
        this.io = menu.io();
    }

    public void run() {
        while (true) {
            io.println();
            io.println("Passengers");
            io.println("1 List passengers");
            io.println("2 Register a passenger");
            io.println("3 Select a passenger");
            io.println("4 Top up wallet");
            io.println("5 Choose payment method");
            io.println("0 Back");
            int choice = io.readInt("Choice: ", 0, 5);
            if (choice == 0) {
                return;
            }
            switch (choice) {
                case 1:
                    Menu.guard(io, this::list);
                    break;
                case 2:
                    Menu.guard(io, this::register);
                    break;
                case 3:
                    Menu.guard(io, this::select);
                    break;
                case 4:
                    Menu.guard(io, this::topUp);
                    break;
                case 5:
                    Menu.guard(io, this::choosePaymentMethod);
                    break;
                default:
                    break;
            }
        }
    }

    private void list() {
        List<List<String>> rows = new ArrayList<>();
        for (Passenger passenger : registry.passengerService().all()) {
            rows.add(List.of(passenger.getId(), passenger.getName(), passenger.getCategory().name(),
                    TableFormatter.money(passenger.getWallet().balance())));
        }
        io.println(TableFormatter.format(List.of("Id", "Name", "Category", "Wallet"), rows).stripTrailing());
    }

    private void register() throws Exception {
        String name = io.readLine("Name: ");
        int age = io.readInt("Age (0-120): ", 0, 120);
        int categoryChoice = io.readInt(
                "Category (1 Adult, 2 Student, 3 Senior, 4 Child): ", 1, 4);
        PassengerCategory category = switch (categoryChoice) {
            case 1 -> PassengerCategory.ADULT;
            case 2 -> PassengerCategory.STUDENT;
            case 3 -> PassengerCategory.SENIOR;
            default -> PassengerCategory.CHILD;
        };
        Passenger passenger = registry.registerPassenger(name, age, category);
        menu.select(passenger);
        io.println("Registered " + passenger.getId() + " " + passenger.getName()
                + " (" + passenger.getCategory() + ").");
    }

    private void select() {
        String id = io.readLine("Passenger id: ");
        Passenger passenger = registry.findPassenger(id).orElse(null);
        if (passenger == null) {
            io.println("Unknown passenger " + id + ".");
            return;
        }
        menu.select(passenger);
        io.println("Selected " + passenger.getId() + " " + passenger.getName() + ".");
    }

    private void topUp() throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        BigDecimal amount = io.readAmount("Amount to add: ");
        BigDecimal balance = registry.topUp(passenger.getId(), amount);
        io.println("Wallet balance: " + TableFormatter.money(balance));
    }

    private void choosePaymentMethod() throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        io.println("1 Wallet");
        io.println("2 UPI");
        io.println("3 Card");
        io.println("0 Cancel");
        int choice = io.readInt("Choice: ", 0, 3);
        if (choice == 0) {
            return;
        }
        PaymentMethod method;
        if (choice == 1) {
            method = registry.setPaymentMethod(passenger.getId(), PaymentType.WALLET, "");
        } else if (choice == 2) {
            String upiId = io.readLine("UPI id (name@bank): ");
            method = registry.setPaymentMethod(passenger.getId(), PaymentType.UPI, upiId);
        } else {
            String cardNumber = io.readSecret("Card number: ");
            method = registry.setPaymentMethod(passenger.getId(), PaymentType.CARD, cardNumber);
        }
        io.println("Payment method: " + method.maskedInstrument());
    }
}
