// Role: Wires repositories, the seed network, fares, payments, booking and search, and loads/saves data.
// Inputs: A data directory and a Clock; facade calls for register, top-up, method, search, book, cancel, pass.
// Output: A fully wired registry, its LoadReport, and a flush after every successful mutation.
// Threats: Inconsistent wiring, unflushed mutations, reseeding existing data, stale vehicle occupancy, clock drift.
// Stack: java.math.BigDecimal, java.nio.file.Files, java.nio.file.Path, java.time.Clock, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.Optional, netlink.booking.BookingService, netlink.booking.PolicyFactory, netlink.fare.FareCalculator, netlink.fare.FareStrategyFactory, netlink.model.Journey, netlink.model.Passenger, netlink.model.PassType, netlink.model.PaymentType, netlink.model.Ticket, netlink.model.TravelPass, netlink.network.DistanceCostEstimator, netlink.network.JourneyPlanner, netlink.network.NetworkGraph, netlink.network.RouteSearchService, netlink.network.SearchCriteria, netlink.payment.PassService, netlink.payment.PaymentFactory, netlink.payment.PaymentMethod, netlink.payment.PaymentService, netlink.persistence.DataLoader, netlink.persistence.DataSaver, netlink.persistence.LoadReport, netlink.persistence.SeedData, netlink.repository.PassRepository, netlink.repository.PassengerRepository, netlink.repository.TicketRepository, netlink.repository.TransactionRepository, netlink.exception.InvalidRouteException, netlink.exception.InvalidTicketStateException, netlink.exception.PaymentFailedException, netlink.exception.PersistenceException, netlink.exception.SeatUnavailableException, netlink.exception.ValidationException, netlink.exception.BookingWindowException
package netlink.service;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import netlink.booking.BookingService;
import netlink.booking.PolicyFactory;
import netlink.exception.BookingWindowException;
import netlink.exception.InvalidRouteException;
import netlink.exception.InvalidTicketStateException;
import netlink.exception.PaymentFailedException;
import netlink.exception.PersistenceException;
import netlink.exception.SeatUnavailableException;
import netlink.exception.ValidationException;
import netlink.fare.FareCalculator;
import netlink.fare.FareStrategyFactory;
import netlink.model.Journey;
import netlink.model.Passenger;
import netlink.model.PassType;
import netlink.model.PaymentType;
import netlink.model.Ticket;
import netlink.model.TravelPass;
import netlink.network.DistanceCostEstimator;
import netlink.network.JourneyPlanner;
import netlink.network.NetworkGraph;
import netlink.network.RouteSearchService;
import netlink.network.SearchCriteria;
import netlink.payment.PassService;
import netlink.payment.PaymentFactory;
import netlink.payment.PaymentMethod;
import netlink.payment.PaymentService;
import netlink.persistence.DataLoader;
import netlink.persistence.DataSaver;
import netlink.persistence.LoadReport;
import netlink.persistence.SeedData;
import netlink.repository.PassRepository;
import netlink.repository.PassengerRepository;
import netlink.repository.TicketRepository;
import netlink.repository.TransactionRepository;

public final class ServiceRegistry {

    private final Path dataDir;
    private final Clock clock;
    private final NetworkGraph graph;
    private final InMemoryVehicleRegistry vehicleRegistry;
    private final PassengerRepository passengers;
    private final TicketRepository tickets;
    private final PassRepository passes;
    private final TransactionRepository transactions;
    private final PaymentFactory paymentFactory;
    private final PaymentService payments;
    private final PassService passService;
    private final FareCalculator fareCalculator;
    private final BookingService bookingService;
    private final RouteSearchService routeSearch;
    private final JourneyPlanner journeyPlanner;
    private final PassengerService passengerService;
    private final VehicleService vehicleService;
    private final ScheduleService scheduleService;
    private final DataSaver saver;

    private LoadReport loadReport = new LoadReport(java.util.Map.of(), List.of());

    private ServiceRegistry(Path dataDir, Clock clock)
            throws ValidationException, InvalidRouteException, PersistenceException {
        this.dataDir = dataDir;
        this.clock = clock;
        this.graph = SeedData.buildNetwork();
        List<netlink.model.Route> routes = new ArrayList<>(graph.getRoutes());
        this.vehicleRegistry = InMemoryVehicleRegistry.fromRoutes(routes);
        this.passengers = new PassengerRepository();
        this.tickets = new TicketRepository();
        this.passes = new PassRepository();
        this.transactions = new TransactionRepository();
        this.paymentFactory = new PaymentFactory();
        this.payments = new PaymentService(transactions, clock);
        this.passService = new PassService(passes, payments, clock);
        this.fareCalculator = new FareCalculator(new FareStrategyFactory(), passService);
        this.bookingService = new BookingService(fareCalculator, new PolicyFactory(), vehicleRegistry,
                payments, tickets, clock);
        this.routeSearch = new RouteSearchService(graph, new DistanceCostEstimator());
        this.journeyPlanner = new JourneyPlanner(graph);
        this.passengerService = new PassengerService(passengers);
        this.vehicleService = new VehicleService(vehicleRegistry);
        this.scheduleService = new ScheduleService();
        this.saver = new DataSaver(dataDir, passengers, tickets, passes, transactions, payments);
    }

    public static ServiceRegistry create(Path dataDir, Clock clock)
            throws PersistenceException, ValidationException, InvalidRouteException {
        if (dataDir == null || clock == null) {
            throw new ValidationException("a registry needs a data directory and a clock");
        }
        ServiceRegistry registry = new ServiceRegistry(dataDir, clock);
        registry.loadReport = DataLoader.load(dataDir, registry);
        registry.payments.bindWallets(id -> registry.passengers.findById(id)
                .map(Passenger::getWallet).orElse(null));
        if (!Files.exists(dataDir.resolve(DataSaver.PASSENGERS_FILE))) {
            SeedData.seedPassengers(registry.passengerService);
            registry.saver.flushAll();
        }
        return registry;
    }

    public Passenger registerPassenger(String name, int age,
            netlink.model.PassengerCategory category) throws ValidationException, PersistenceException {
        Passenger passenger = passengerService.register(name, age, category);
        saver.flushAll();
        return passenger;
    }

    public BigDecimal topUp(String passengerId, BigDecimal amount)
            throws ValidationException, PersistenceException {
        BigDecimal balance = passengerService.topUp(passengerId, amount);
        saver.flushAll();
        return balance;
    }

    public PaymentMethod setPaymentMethod(String passengerId, PaymentType type, String credential)
            throws ValidationException, PersistenceException {
        passengerService.find(passengerId)
                .orElseThrow(() -> new ValidationException("unknown passenger " + passengerId));
        PaymentMethod method = paymentFactory.create(type, credential, clock);
        payments.setMethod(passengerId, method);
        saver.flushAll();
        return method;
    }

    public List<Journey> search(String originId, String destinationId, SearchCriteria criteria,
            LocalDateTime departureTime) throws ValidationException, InvalidRouteException {
        return routeSearch.search(originId, destinationId, criteria, departureTime);
    }

    public Ticket book(Passenger passenger, Journey journey) throws ValidationException,
            BookingWindowException, SeatUnavailableException, PaymentFailedException, PersistenceException {
        Ticket ticket = bookingService.book(passenger, journey);
        saver.flushAll();
        return ticket;
    }

    public Ticket cancel(String ticketId, String passengerId) throws ValidationException,
            InvalidTicketStateException, PaymentFailedException, PersistenceException {
        Ticket ticket = bookingService.cancel(ticketId, passengerId);
        saver.flushAll();
        return ticket;
    }

    public TravelPass buyPass(Passenger passenger, PassType type)
            throws ValidationException, PaymentFailedException, PersistenceException {
        TravelPass pass = passService.purchase(passenger, type);
        saver.flushAll();
        return pass;
    }

    public List<Ticket> ticketsFor(String passengerId) {
        return tickets.findByPassenger(passengerId);
    }

    public List<TravelPass> passesFor(String passengerId) {
        return passes.findByPassenger(passengerId);
    }

    public void close() throws PersistenceException {
        saver.flushAll();
    }

    public LoadReport loadReport() {
        return loadReport;
    }

    public NetworkGraph graph() {
        return graph;
    }

    public InMemoryVehicleRegistry vehicles() {
        return vehicleRegistry;
    }

    public PassengerRepository passengers() {
        return passengers;
    }

    public TicketRepository tickets() {
        return tickets;
    }

    public PassRepository passes() {
        return passes;
    }

    public TransactionRepository transactions() {
        return transactions;
    }

    public PaymentService payments() {
        return payments;
    }

    public PassengerService passengerService() {
        return passengerService;
    }

    public VehicleService vehicleService() {
        return vehicleService;
    }

    public ScheduleService scheduleService() {
        return scheduleService;
    }

    public JourneyPlanner journeyPlanner() {
        return journeyPlanner;
    }

    public FareCalculator fareCalculator() {
        return fareCalculator;
    }

    public Clock clock() {
        return clock;
    }

    public Path dataDir() {
        return dataDir;
    }

    public Optional<Passenger> findPassenger(String passengerId) {
        return passengerService.find(passengerId);
    }
}
