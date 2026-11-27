// Role: Loads passengers, passes, transactions, tickets and legs from CSV, skipping bad rows into a report.
// Inputs: Data directory and the wired ServiceRegistry parts (graph, repositories, payment and passenger services).
// Output: A LoadReport with per-file counts and "file:line reason" warnings; seats re-reserved for CONFIRMED tickets.
// Threats: One corrupt row aborting the load, orphan legs, duplicate ids, seat re-reservation overbooking, id reuse.
// Stack: java.math.BigDecimal, java.nio.file.Files, java.nio.file.Path, java.time.LocalDateTime, java.util.ArrayList, java.util.Comparator, java.util.HashMap, java.util.HashSet, java.util.LinkedHashMap, java.util.List, java.util.Map, java.util.Set, netlink.booking.SeatAllocation, netlink.exception.NetLinkException, netlink.exception.PersistenceException, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.PassType, netlink.model.PaymentStatus, netlink.model.PaymentType, netlink.model.Route, netlink.model.Stop, netlink.model.Ticket, netlink.model.TicketStatus, netlink.model.Transaction, netlink.model.TransactionKind, netlink.model.TransportMode, netlink.model.TravelPass, netlink.model.Vehicle, netlink.payment.UpiPayment, netlink.service.ServiceRegistry
package netlink.persistence;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import netlink.booking.SeatAllocation;
import netlink.exception.NetLinkException;
import netlink.exception.PersistenceException;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.PassType;
import netlink.model.PaymentStatus;
import netlink.model.PaymentType;
import netlink.model.Route;
import netlink.model.Stop;
import netlink.model.Ticket;
import netlink.model.TicketStatus;
import netlink.model.Transaction;
import netlink.model.TransactionKind;
import netlink.model.TransportMode;
import netlink.model.TravelPass;
import netlink.model.Vehicle;
import netlink.payment.UpiPayment;
import netlink.service.ServiceRegistry;

public final class DataLoader {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private DataLoader() {
    }

    public static LoadReport load(Path dataDir, ServiceRegistry parts) throws PersistenceException {
        if (dataDir == null || parts == null) {
            throw new PersistenceException("a load needs a data directory and a registry");
        }
        Path directory = dataDir.toAbsolutePath();
        if (Files.exists(directory) && !Files.isDirectory(directory)) {
            throw new PersistenceException("data path is not a directory: " + directory);
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();

        counts.put(DataSaver.PASSENGERS_FILE, loadPassengers(directory, parts, warnings));
        counts.put(DataSaver.PASSES_FILE, loadPasses(directory, parts, warnings));
        counts.put(DataSaver.TRANSACTIONS_FILE, loadTransactions(directory, parts, warnings));
        int[] tickets = loadTickets(directory, parts, warnings);
        counts.put(DataSaver.TICKETS_FILE, tickets[0]);
        counts.put(DataSaver.TICKET_LEGS_FILE, tickets[1]);
        return new LoadReport(counts, warnings);
    }

    private static int loadPassengers(Path directory, ServiceRegistry parts, List<String> warnings)
            throws PersistenceException {
        Path file = directory.resolve(DataSaver.PASSENGERS_FILE);
        List<String> lines = FileStore.readLines(file);
        int loaded = 0;
        for (int index = 1; index < lines.size(); index++) {
            int lineNo = index + 1;
            if (lines.get(index).isBlank()) {
                continue;
            }
            try {
                List<String> fields = CsvCodec.parse(lines.get(index));
                requireColumns(fields, 7);
                String id = fields.get(0).trim();
                if (!id.matches("P\\d{3,}")) {
                    throw new IllegalArgumentException("bad passenger id " + id);
                }
                if (parts.passengers().findById(id).isPresent()) {
                    throw new IllegalArgumentException("duplicate passenger id " + id);
                }
                int age = Integer.parseInt(fields.get(2).trim());
                PassengerCategory category = PassengerCategory.valueOf(fields.get(3).trim());
                BigDecimal balance = new BigDecimal(fields.get(4).trim());
                if (balance.signum() < 0) {
                    throw new IllegalArgumentException("negative wallet balance " + balance);
                }
                String typeText = fields.get(5).trim();
                PaymentType savedType = typeText.isEmpty() ? PaymentType.WALLET
                        : PaymentType.valueOf(typeText);
                String upiId = fields.get(6).trim();
                if (savedType == PaymentType.UPI && upiId.isEmpty()) {
                    throw new IllegalArgumentException("UPI method saved without a UPI id");
                }
                Passenger passenger = new Passenger(id, fields.get(1), age, category, balance);
                parts.passengers().save(passenger);
                parts.passengerService().ensureSequenceAbove(id);
                if (savedType == PaymentType.UPI) {
                    parts.payments().setMethod(id, new UpiPayment(upiId, parts.clock()));
                }
                loaded++;
            } catch (RuntimeException | NetLinkException failure) {
                warnings.add(file.getFileName() + ":" + lineNo + " " + reason(failure));
            }
        }
        return loaded;
    }

    private static int loadPasses(Path directory, ServiceRegistry parts, List<String> warnings)
            throws PersistenceException {
        Path file = directory.resolve(DataSaver.PASSES_FILE);
        List<String> lines = FileStore.readLines(file);
        int loaded = 0;
        for (int index = 1; index < lines.size(); index++) {
            int lineNo = index + 1;
            if (lines.get(index).isBlank()) {
                continue;
            }
            try {
                List<String> fields = CsvCodec.parse(lines.get(index));
                requireColumns(fields, 6);
                String id = fields.get(0).trim();
                String passengerId = fields.get(1).trim();
                requirePassenger(parts, passengerId);
                if (parts.passes().findById(id).isPresent()) {
                    throw new IllegalArgumentException("duplicate pass id " + id);
                }
                PassType type = PassType.valueOf(fields.get(2).trim());
                LocalDateTime validFrom = LocalDateTime.parse(fields.get(3).trim());
                LocalDateTime validTo = LocalDateTime.parse(fields.get(4).trim());
                BigDecimal price = new BigDecimal(fields.get(5).trim());
                parts.passes().save(TravelPass.restore(id, passengerId, type, validFrom, validTo, price));
                loaded++;
            } catch (RuntimeException | NetLinkException failure) {
                warnings.add(file.getFileName() + ":" + lineNo + " " + reason(failure));
            }
        }
        return loaded;
    }

    private static int loadTransactions(Path directory, ServiceRegistry parts, List<String> warnings)
            throws PersistenceException {
        Path file = directory.resolve(DataSaver.TRANSACTIONS_FILE);
        List<String> lines = FileStore.readLines(file);
        int loaded = 0;
        for (int index = 1; index < lines.size(); index++) {
            int lineNo = index + 1;
            if (lines.get(index).isBlank()) {
                continue;
            }
            try {
                List<String> fields = CsvCodec.parse(lines.get(index));
                requireColumns(fields, 10);
                String id = fields.get(0).trim();
                String passengerId = fields.get(1).trim();
                requirePassenger(parts, passengerId);
                if (parts.transactions().findById(id).isPresent()) {
                    throw new IllegalArgumentException("duplicate transaction id " + id);
                }
                BigDecimal amount = new BigDecimal(fields.get(2).trim());
                PaymentType type = PaymentType.valueOf(fields.get(3).trim());
                TransactionKind kind = TransactionKind.valueOf(fields.get(4).trim());
                PaymentStatus status = PaymentStatus.valueOf(fields.get(5).trim());
                LocalDateTime timestamp = LocalDateTime.parse(fields.get(6).trim());
                String linked = fields.get(8).trim();
                parts.transactions().save(Transaction.restore(id, passengerId, amount, type, kind, status,
                        timestamp, fields.get(7), linked.isEmpty() ? null : linked, fields.get(9)));
                loaded++;
            } catch (RuntimeException | NetLinkException failure) {
                warnings.add(file.getFileName() + ":" + lineNo + " " + reason(failure));
            }
        }
        parts.payments().restoreHistory(parts.transactions().findAll());
        return loaded;
    }

    private static int[] loadTickets(Path directory, ServiceRegistry parts, List<String> warnings)
            throws PersistenceException {
        Map<String, List<LegEntry>> legsByTicket = new LinkedHashMap<>();
        Path legFile = directory.resolve(DataSaver.TICKET_LEGS_FILE);
        List<String> legLines = FileStore.readLines(legFile);
        int loadedLegs = 0;
        for (int index = 1; index < legLines.size(); index++) {
            int lineNo = index + 1;
            if (legLines.get(index).isBlank()) {
                continue;
            }
            try {
                List<String> fields = CsvCodec.parse(legLines.get(index));
                requireColumns(fields, 11);
                String ticketId = fields.get(0).trim();
                int legIndex = Integer.parseInt(fields.get(1).trim());
                Route route = parts.graph().requireRoute(fields.get(2).trim());
                Stop from = parts.graph().requireStop(fields.get(3).trim());
                Stop to = parts.graph().requireStop(fields.get(4).trim());
                Leg leg = new Leg(route, from, to, new BigDecimal(fields.get(5).trim()),
                        Integer.parseInt(fields.get(6).trim()), LocalDateTime.parse(fields.get(7).trim()));
                BigDecimal fare = new BigDecimal(fields.get(8).trim());
                SeatAllocation allocation = allocationFor(route, fields.get(9).trim(),
                        leg.getDeparture(), fields.get(10).trim());
                legsByTicket.computeIfAbsent(ticketId, key -> new ArrayList<>())
                        .add(new LegEntry(legIndex, leg, allocation, fare, lineNo));
                loadedLegs++;
            } catch (RuntimeException | NetLinkException failure) {
                warnings.add(legFile.getFileName() + ":" + lineNo + " " + reason(failure));
            }
        }

        Path file = directory.resolve(DataSaver.TICKETS_FILE);
        List<String> lines = FileStore.readLines(file);
        int loadedTickets = 0;
        Set<String> knownTickets = new HashSet<>();
        for (int index = 1; index < lines.size(); index++) {
            int lineNo = index + 1;
            if (lines.get(index).isBlank()) {
                continue;
            }
            try {
                List<String> fields = CsvCodec.parse(lines.get(index));
                requireColumns(fields, 8);
                String id = fields.get(0).trim();
                String passengerId = fields.get(1).trim();
                requirePassenger(parts, passengerId);
                if (parts.tickets().findById(id).isPresent()) {
                    throw new IllegalArgumentException("duplicate ticket id " + id);
                }
                List<LegEntry> entries = legsByTicket.get(id);
                if (entries == null || entries.isEmpty()) {
                    throw new IllegalArgumentException("ticket has no leg rows");
                }
                entries.sort(Comparator.comparingInt(entry -> entry.index));
                List<Leg> legs = new ArrayList<>();
                List<SeatAllocation> allocations = new ArrayList<>();
                List<BigDecimal> fares = new ArrayList<>();
                for (int legIndex = 0; legIndex < entries.size(); legIndex++) {
                    LegEntry entry = entries.get(legIndex);
                    if (entry.index != legIndex) {
                        throw new IllegalArgumentException("leg indexes are not contiguous");
                    }
                    legs.add(entry.leg);
                    allocations.add(entry.allocation);
                    fares.add(entry.fare);
                }
                BigDecimal totalPaid = new BigDecimal(fields.get(2).trim());
                TicketStatus status = TicketStatus.valueOf(fields.get(4).trim());
                LocalDateTime bookedAt = LocalDateTime.parse(fields.get(5).trim());
                String cancelledText = fields.get(6).trim();
                BigDecimal refund = fields.get(7).trim().isEmpty() ? ZERO
                        : new BigDecimal(fields.get(7).trim());
                Ticket ticket = Ticket.restore(id, passengerId, legs, allocations, fares, totalPaid,
                        fields.get(3), bookedAt);
                if (status == TicketStatus.CANCELLED) {
                    if (cancelledText.isEmpty()) {
                        throw new IllegalArgumentException("cancelled ticket without a cancelledAt time");
                    }
                    ticket.cancel(LocalDateTime.parse(cancelledText), refund);
                }
                if (ticket.isConfirmed()) {
                    reserveSeats(ticket, parts);
                }
                knownTickets.add(id);
                parts.tickets().save(ticket);
                loadedTickets++;
            } catch (RuntimeException | NetLinkException failure) {
                warnings.add(file.getFileName() + ":" + lineNo + " " + reason(failure));
            }
        }

        for (Map.Entry<String, List<LegEntry>> entry : legsByTicket.entrySet()) {
            if (!knownTickets.contains(entry.getKey()) && !entry.getValue().isEmpty()) {
                warnings.add(legFile.getFileName() + ":" + entry.getValue().get(0).lineNo
                        + " orphan leg row for ticket " + entry.getKey());
            }
        }
        return new int[] {loadedTickets, loadedLegs};
    }

    private static void reserveSeats(Ticket ticket, ServiceRegistry parts)
            throws NetLinkException {
        List<SeatAllocation> held = new ArrayList<>();
        try {
            for (int index = 0; index < ticket.getLegs().size(); index++) {
                Leg leg = ticket.getLegs().get(index);
                Vehicle vehicle = parts.vehicles().vehicleFor(leg.getRoute());
                held.add(vehicle.reserve(leg.getDeparture(),
                        ticket.getAllocations().get(index).getSeatNumber()));
            }
        } catch (NetLinkException failure) {
            for (int index = 0; index < held.size(); index++) {
                parts.vehicles().vehicleFor(ticket.getLegs().get(index).getRoute())
                        .release(held.get(index));
            }
            throw failure;
        }
    }

    private static SeatAllocation allocationFor(Route route, String vehicleId, LocalDateTime departure,
            String seats) throws NetLinkException {
        if (vehicleId.isEmpty()) {
            throw new IllegalArgumentException("leg row without a vehicle id");
        }
        if (route.getMode() == TransportMode.METRO) {
            return new SeatAllocation(vehicleId, departure, null, Integer.parseInt(seats.trim()));
        }
        int seat = Integer.parseInt(seats.split(";")[0].trim());
        return new SeatAllocation(vehicleId, departure, seat, 1);
    }

    private static void requirePassenger(ServiceRegistry parts, String passengerId) {
        if (parts.passengers().findById(passengerId).isEmpty()) {
            throw new IllegalArgumentException("unknown passenger " + passengerId);
        }
    }

    private static void requireColumns(List<String> fields, int expected) {
        if (fields.size() != expected) {
            throw new IllegalArgumentException("expected " + expected + " columns, got " + fields.size());
        }
    }

    private static String reason(Throwable failure) {
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    /** One leg row with the line it came from, so orphans can be reported precisely. */
    private static final class LegEntry {

        private final int index;
        private final Leg leg;
        private final SeatAllocation allocation;
        private final BigDecimal fare;
        private final int lineNo;

        private LegEntry(int index, Leg leg, SeatAllocation allocation, BigDecimal fare, int lineNo) {
            this.index = index;
            this.leg = leg;
            this.allocation = allocation;
            this.fare = fare;
            this.lineNo = lineNo;
        }
    }
}
