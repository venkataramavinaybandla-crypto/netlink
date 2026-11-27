// Role: Travel pass submenu: catalogue, purchase after confirmation, and the passenger's passes.
// Inputs: Menu context, pass type choice, confirmation answers and the injected Clock.
// Output: Catalogue/pass tables and purchase confirmations with the new wallet balance.
// Threats: Buying without a passenger, wrong scope text, active/expired decided against the wrong time.
// Stack: java.time.LocalDateTime, java.time.format.DateTimeFormatter, java.util.ArrayList, java.util.List, netlink.model.PassType, netlink.model.Passenger, netlink.model.TravelPass, netlink.model.TransportMode, netlink.service.ServiceRegistry, netlink.ui.TableFormatter, netlink.ui.ConsoleIO, netlink.ui.Menu
package netlink.ui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import netlink.model.PassType;
import netlink.model.Passenger;
import netlink.model.TransportMode;
import netlink.model.TravelPass;
import netlink.service.ServiceRegistry;

public final class PassMenu {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Menu menu;
    private final ServiceRegistry registry;
    private final ConsoleIO io;

    public PassMenu(Menu menu) {
        this.menu = menu;
        this.registry = menu.registry();
        this.io = menu.io();
    }

    public void run() {
        while (true) {
            io.println();
            io.println("Travel Passes");
            io.println("1 Pass catalogue");
            io.println("2 Buy a pass");
            io.println("3 My passes");
            io.println("0 Back");
            int choice = io.readInt("Choice: ", 0, 3);
            if (choice == 0) {
                return;
            }
            switch (choice) {
                case 1:
                    Menu.guard(io, this::catalogue);
                    break;
                case 2:
                    Menu.guard(io, this::buy);
                    break;
                case 3:
                    Menu.guard(io, this::myPasses);
                    break;
                default:
                    break;
            }
        }
    }

    private void catalogue() {
        List<List<String>> rows = new ArrayList<>();
        for (PassType type : PassType.values()) {
            rows.add(List.of(type.name(), Integer.toString(type.getDurationDays()),
                    scopeText(type), TableFormatter.money(type.getPrice())));
        }
        io.println(TableFormatter.format(List.of("Type", "Days", "Scope", "Price"), rows)
                .stripTrailing());
    }

    private static String scopeText(PassType type) {
        if (type.getScope().isEmpty()) {
            return "ALL";
        }
        StringBuilder text = new StringBuilder();
        for (TransportMode mode : type.getScope()) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(mode.getDisplayName());
        }
        return text.toString();
    }

    private void buy() throws Exception {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        catalogue();
        int number = io.readInt("Pass type (0 to cancel): ", 0, PassType.values().length);
        if (number == 0) {
            return;
        }
        PassType type = PassType.values()[number - 1];
        String confirm = io.readChoice("Buy " + type.name() + " for "
                + TableFormatter.money(type.getPrice()) + " (y/n): ", "y", "n");
        if (!confirm.equals("y")) {
            io.println("Purchase abandoned.");
            return;
        }
        TravelPass pass = registry.buyPass(passenger, type);
        io.println("Bought " + pass.getType().name() + " " + pass.getId() + " valid "
                + STAMP.format(pass.getValidFrom()) + " to " + STAMP.format(pass.getValidTo()) + ".");
        io.println("Wallet balance: " + TableFormatter.money(passenger.getWallet().balance()));
    }

    private void myPasses() {
        Passenger passenger = menu.selected();
        if (passenger == null) {
            io.println("Select a passenger first");
            return;
        }
        LocalDateTime now = LocalDateTime.now(menu.clock());
        List<List<String>> rows = new ArrayList<>();
        for (TravelPass pass : registry.passesFor(passenger.getId())) {
            rows.add(List.of(pass.getId(), pass.getType().name(), STAMP.format(pass.getValidFrom()),
                    STAMP.format(pass.getValidTo()), pass.isValidAt(now) ? "active" : "expired"));
        }
        io.println(TableFormatter.format(List.of("Pass", "Type", "From", "To", "Status"), rows)
                .stripTrailing());
    }
}
