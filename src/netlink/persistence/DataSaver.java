// Role: Snapshots every repository into the five data files, writing each one atomically.
// Inputs: Data directory, passenger/ticket/pass/transaction repositories and PaymentService.
// Output: passengers.csv, tickets.csv, ticket_legs.csv, passes.csv, transactions.csv with header rows.
// Threats: Mixed files when a write fails, full card numbers reaching disk, mutable snapshots, interleaved flushes.
// Stack: java.math.BigDecimal, java.nio.file.Path, java.time.LocalDateTime, java.util.ArrayList, java.util.List, netlink.booking.SeatAllocation, netlink.model.Leg, netlink.model.Passenger, netlink.model.Ticket, netlink.model.Transaction, netlink.model.TravelPass, netlink.payment.PaymentService, netlink.repository.PassRepository, netlink.repository.PassengerRepository, netlink.repository.TicketRepository, netlink.repository.TransactionRepository, netlink.exception.PersistenceException
package netlink.persistence;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import netlink.booking.SeatAllocation;
import netlink.exception.PersistenceException;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.Ticket;
import netlink.model.Transaction;
import netlink.model.TravelPass;
import netlink.payment.PaymentService;
import netlink.repository.PassRepository;
import netlink.repository.PassengerRepository;
import netlink.repository.TicketRepository;
import netlink.repository.TransactionRepository;

public final class DataSaver {

    public static final String PASSENGERS_FILE = "passengers.csv";
    public static final String TICKETS_FILE = "tickets.csv";
    public static final String TICKET_LEGS_FILE = "ticket_legs.csv";
    public static final String PASSES_FILE = "passes.csv";
    public static final String TRANSACTIONS_FILE = "transactions.csv";

    private static final List<String> PASSENGER_HEADER = List.of("id", "name", "age", "category",
            "walletBalance", "savedPaymentType", "upiId");
    private static final List<String> TICKET_HEADER = List.of("id", "passengerId", "totalPaid",
            "paymentReference", "status", "bookedAt", "cancelledAt", "refundAmount");
    private static final List<String> LEG_HEADER = List.of("ticketId", "legIndex", "routeId",
            "fromStopId", "toStopId", "distanceKm", "travelMinutes", "departure", "paidFare",
            "vehicleId", "seats");
    private static final List<String> PASS_HEADER = List.of("id", "passengerId", "passType",
            "validFrom", "validTo", "price");
    private static final List<String> TRANSACTION_HEADER = List.of("id", "passengerId", "amount",
            "paymentType", "kind", "status", "timestamp", "reference", "linkedTransactionId",
            "maskedInstrument");

    private final Object flushLock = new Object();
    private final Path dataDir;
    private final PassengerRepository passengers;
    private final TicketRepository tickets;
    private final PassRepository passes;
    private final TransactionRepository transactions;
    private final PaymentService payments;

    public DataSaver(Path dataDir, PassengerRepository passengers, TicketRepository tickets,
            PassRepository passes, TransactionRepository transactions, PaymentService payments) {
        if (dataDir == null || passengers == null || tickets == null || passes == null
                || transactions == null || payments == null) {
            throw new IllegalArgumentException("every DataSaver dependency is required");
        }
        this.dataDir = dataDir;
        this.passengers = passengers;
        this.tickets = tickets;
        this.passes = passes;
        this.transactions = transactions;
        this.payments = payments;
    }

    /** One lock, one snapshot, five atomic writes: files are consistent per file, not across files. */
    public void flushAll() throws PersistenceException {
        synchronized (flushLock) {
            List<String> passengerLines = new ArrayList<>();
            passengerLines.add(CsvCodec.format(PASSENGER_HEADER));
            for (Passenger passenger : passengers.findAll()) {
                passengerLines.add(CsvCodec.format(List.of(passenger.getId(), passenger.getName(),
                        Integer.toString(passenger.getAge()), passenger.getCategory().name(),
                        passenger.getWallet().balance().toPlainString(),
                        payments.savedType(passenger.getId()).name(),
                        payments.savedUpiId(passenger.getId()))));
            }

            List<String> passLines = new ArrayList<>();
            passLines.add(CsvCodec.format(PASS_HEADER));
            for (TravelPass pass : passes.findAll()) {
                passLines.add(CsvCodec.format(List.of(pass.getId(), pass.getPassengerId(),
                        pass.getType().name(), pass.getValidFrom().toString(),
                        pass.getValidTo().toString(), pass.getPrice().toPlainString())));
            }

            List<String> transactionLines = new ArrayList<>();
            transactionLines.add(CsvCodec.format(TRANSACTION_HEADER));
            for (Transaction transaction : transactions.findAll()) {
                transactionLines.add(CsvCodec.format(List.of(transaction.getId(),
                        transaction.getPassengerId(), transaction.getAmount().toPlainString(),
                        transaction.getType().name(), transaction.getKind().name(),
                        transaction.getStatus().name(), transaction.getTimestamp().toString(),
                        transaction.getReference(),
                        transaction.getLinkedTransactionId() == null ? ""
                                : transaction.getLinkedTransactionId(),
                        transaction.getMaskedInstrument())));
            }

            List<String> ticketLines = new ArrayList<>();
            ticketLines.add(CsvCodec.format(TICKET_HEADER));
            List<String> legLines = new ArrayList<>();
            legLines.add(CsvCodec.format(LEG_HEADER));
            for (Ticket ticket : tickets.findAll()) {
                ticketLines.add(CsvCodec.format(List.of(ticket.getId(), ticket.getPassengerId(),
                        ticket.getTotalPaid().toPlainString(), ticket.getPaymentReference(),
                        ticket.getStatus().name(), ticket.getBookedAt().toString(),
                        ticket.getCancelledAt() == null ? "" : ticket.getCancelledAt().toString(),
                        ticket.getRefundAmount().toPlainString())));
                for (int index = 0; index < ticket.getLegs().size(); index++) {
                    Leg leg = ticket.getLegs().get(index);
                    SeatAllocation allocation = ticket.getAllocations().get(index);
                    legLines.add(CsvCodec.format(List.of(ticket.getId(), Integer.toString(index),
                            leg.getRoute().getId(), leg.getBoardingStop().getId(),
                            leg.getAlightingStop().getId(), leg.getDistanceKm().toPlainString(),
                            Integer.toString(leg.getTravelMinutes()), leg.getDeparture().toString(),
                            ticket.getPaidFares().get(index).toPlainString(),
                            allocation.getVehicleId(), seatText(allocation))));
                }
            }

            FileStore.writeAtomic(dataDir.resolve(PASSENGERS_FILE), passengerLines);
            FileStore.writeAtomic(dataDir.resolve(PASSES_FILE), passLines);
            FileStore.writeAtomic(dataDir.resolve(TRANSACTIONS_FILE), transactionLines);
            FileStore.writeAtomic(dataDir.resolve(TICKETS_FILE), ticketLines);
            FileStore.writeAtomic(dataDir.resolve(TICKET_LEGS_FILE), legLines);
        }
    }

    private static String seatText(SeatAllocation allocation) {
        if (allocation.isSeatNumbered()) {
            return String.valueOf(allocation.getSeatNumber());
        }
        return String.valueOf(allocation.getQuantity());
    }
}
