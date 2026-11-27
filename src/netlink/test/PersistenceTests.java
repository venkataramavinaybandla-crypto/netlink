// Role: Verifies CSV/FileStore behaviour, seeding, full round trip, id resume, card safety and corrupt rows.
// Inputs: Temp data directories, MutableClock at 2026-12-01T06:00, seed routes and passengers.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Leftover temp dirs, flaky concurrent writes, digit drift in persisted money, silent data loss.
// Stack: java.io.IOException, java.math.BigDecimal, java.nio.charset.StandardCharsets, java.nio.file.Files, java.nio.file.Path, java.time.LocalDateTime, java.util.ArrayList, java.util.Comparator, java.util.HashMap, java.util.List, java.util.Map, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, java.util.stream.Stream, netlink.exception.PaymentFailedException, netlink.exception.PersistenceException, netlink.model.Journey, netlink.model.Leg, netlink.model.Passenger, netlink.model.PassType, netlink.model.PaymentStatus, netlink.model.PaymentType, netlink.model.Stop, netlink.model.Ticket, netlink.model.Transaction, netlink.model.TransactionKind, netlink.model.TravelPass, netlink.persistence.CsvCodec, netlink.persistence.DataSaver, netlink.persistence.FileStore, netlink.persistence.LoadReport, netlink.service.ServiceRegistry
package netlink.test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import netlink.exception.PaymentFailedException;
import netlink.exception.PersistenceException;
import netlink.model.Journey;
import netlink.model.Leg;
import netlink.model.Passenger;
import netlink.model.PassType;
import netlink.model.PaymentStatus;
import netlink.model.PaymentType;
import netlink.model.Stop;
import netlink.model.Ticket;
import netlink.model.Transaction;
import netlink.model.TransactionKind;
import netlink.model.TravelPass;
import netlink.persistence.CsvCodec;
import netlink.persistence.DataSaver;
import netlink.persistence.FileStore;
import netlink.persistence.LoadReport;
import netlink.service.ServiceRegistry;

public final class PersistenceTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);
    private static final LocalDateTime D = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final LocalDateTime TEN = LocalDateTime.of(2026, 12, 1, 10, 0);

    private PersistenceTests() {
    }

    static Path tempDir() throws IOException {
        return Files.createTempDirectory("netlink-data-");
    }

    static void deleteTree(Path directory) throws IOException {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    static Leg leg(ServiceRegistry registry, String routeId, String from, String to, String km,
            int minutes, LocalDateTime departure) throws Exception {
        Stop boarding = registry.graph().requireStop(from);
        Stop alighting = registry.graph().requireStop(to);
        return new Leg(registry.graph().requireRoute(routeId), boarding, alighting,
                new BigDecimal(km), minutes, departure);
    }

    static Journey journey(Leg... legs) throws Exception {
        return new Journey(List.of(legs), 0);
    }

    /** Highest numeric suffix among ids with the given prefix length, so ids can be checked in-process. */
    private static int highestNumber(List<String> ids, int prefixLength) {
        int highest = 0;
        for (String id : ids) {
            highest = Math.max(highest, Integer.parseInt(id.substring(prefixLength)));
        }
        return highest;
    }

    private static String describe(Ticket ticket) {
        StringBuilder text = new StringBuilder();
        text.append(ticket.getId()).append('|').append(ticket.getStatus()).append('|')
                .append(ticket.getTotalPaid().toPlainString()).append('|')
                .append(ticket.getPaymentReference()).append('|').append(ticket.getBookedAt())
                .append('|').append(ticket.getCancelledAt()).append('|')
                .append(ticket.getRefundAmount().toPlainString());
        for (int index = 0; index < ticket.getLegs().size(); index++) {
            Leg leg = ticket.getLegs().get(index);
            text.append("||").append(leg.getRoute().getId()).append(':')
                    .append(leg.getBoardingStop().getId()).append('>')
                    .append(leg.getAlightingStop().getId()).append('@')
                    .append(leg.getDistanceKm().toPlainString()).append('/')
                    .append(leg.getTravelMinutes()).append('/').append(leg.getDeparture())
                    .append('/').append(ticket.getPaidFares().get(index).toPlainString())
                    .append('/').append(ticket.getAllocations().get(index).getVehicleId())
                    .append('/').append(ticket.getAllocations().get(index).getSeatNumber())
                    .append('/').append(ticket.getAllocations().get(index).getQuantity());
        }
        return text.toString();
    }

    private static List<String> describeAll(ServiceRegistry registry) {
        List<String> described = new ArrayList<>();
        for (Ticket ticket : registry.tickets().findAll()) {
            described.add(describe(ticket));
        }
        return described;
    }

    public static void run() {
        TestRunner.check("CsvCodec round-trips awkward fields and rejects unbalanced quotes", () -> {
            List<String> fields = List.of("plain", "with,comma", "say \"hi\"", "",
                    " padded ", "Vinay \u2013 \u20b9 \u0ba4\u0bae\u0bbf\u0bb4\u0bcd");
            List<String> parsed = CsvCodec.parse(CsvCodec.format(fields));
            Assert.assertEquals(fields, parsed, "round trip");
            Assert.assertThrows(PersistenceException.class, () -> CsvCodec.parse("\"unbalanced,ADULT"),
                    "unbalanced quote");
            Assert.assertEquals(List.of("", ""), CsvCodec.parse(","), "two empty fields");
        });

        TestRunner.check("FileStore writes atomically, leaves no temp files and serializes writers", () -> {
            Path directory = tempDir();
            try {
                Path file = directory.resolve("demo.csv");
                Assert.assertEquals(0, FileStore.readLines(file).size(), "missing file is empty");
                FileStore.writeAtomic(file, List.of("a,b", "1,2"));
                Assert.assertEquals(List.of("a,b", "1,2"), FileStore.readLines(file), "round trip");

                int threads = 20;
                ExecutorService pool = Executors.newFixedThreadPool(threads);
                CountDownLatch gate = new CountDownLatch(1);
                List<Future<?>> futures = new ArrayList<>();
                try {
                    for (int writer = 0; writer < threads; writer++) {
                        final int id = writer;
                        futures.add(pool.submit(() -> {
                            gate.await(5, TimeUnit.SECONDS);
                            List<String> lines = new ArrayList<>();
                            for (int line = 0; line < 1000; line++) {
                                lines.add("writer-" + id + "-" + line);
                            }
                            FileStore.writeAtomic(file, lines);
                            return null;
                        }));
                    }
                    gate.countDown();
                    for (Future<?> future : futures) {
                        future.get(60, TimeUnit.SECONDS);
                    }
                } finally {
                    pool.shutdownNow();
                }
                List<String> written = FileStore.readLines(file);
                Assert.assertEquals(1000, written.size(), "one complete content");
                String prefix = written.get(0).split("-")[1];
                for (String line : written) {
                    Assert.assertTrue(line.startsWith("writer-" + prefix + "-"),
                            "file mixes two writers: " + line);
                }
                try (Stream<Path> listing = Files.list(directory)) {
                    Assert.assertEquals(0, listing.filter(path -> path.toString().endsWith(".tmp")).count(),
                            "no temp files remain");
                }
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Seed passengers appear once and survive a restart", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry first = ServiceRegistry.create(directory, clock);
                Assert.assertEquals(5, first.passengerService().all().size(), "five seeds");
                Assert.assertEquals("P001", first.passengerService().all().get(0).getId(), "P001 first");
                BookingTests.assertMoney("500.00",
                        first.findPassenger("P001").orElseThrow().getWallet().balance());
                Assert.assertEquals(0, first.loadReport().warnings().size(), "clean seed load");

                ServiceRegistry second = ServiceRegistry.create(directory, clock);
                Assert.assertEquals(5, second.passengerService().all().size(), "no reseed");
                second.registerPassenger("Nisha", 31, netlink.model.PassengerCategory.ADULT);

                ServiceRegistry third = ServiceRegistry.create(directory, clock);
                Assert.assertEquals(6, third.passengerService().all().size(), "P006 kept");
                Assert.assertEquals("P006", third.passengerService().all().get(5).getId(), "P006 id");
                Assert.assertEquals(0, third.loadReport().warnings().size(), "clean reload");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Full round trip restores wallets, tickets, pass, transactions and seats", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry a = ServiceRegistry.create(directory, clock);
                Passenger p1 = a.findPassenger("P001").orElseThrow();
                Passenger p2 = a.findPassenger("P002").orElseThrow();
                Passenger p3 = a.findPassenger("P003").orElseThrow();
                Passenger p4 = a.findPassenger("P004").orElseThrow();
                Passenger p5 = a.findPassenger("P005").orElseThrow();

                Ticket t1 = a.book(p1, journey(leg(a, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                BookingTests.assertMoney("10.00", t1.getTotalPaid());
                BookingTests.assertMoney("490.00", p1.getWallet().balance());
                Assert.assertEquals(1, t1.getAllocations().get(0).getSeatNumber().intValue(), "seat 1");

                Ticket t3 = a.book(p3, journey(leg(a, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                BookingTests.assertMoney("7.50", t3.getTotalPaid());
                BookingTests.assertMoney("492.50", p3.getWallet().balance());
                Assert.assertEquals(2, t3.getAllocations().get(0).getSeatNumber().intValue(), "seat 2");

                Ticket t2 = a.book(p2, journey(leg(a, "RED", "AIRPORT", "TECHPARK", "6", 12, D)));
                BookingTests.assertMoney("27.00", t2.getTotalPaid());
                BookingTests.assertMoney("473.00", p2.getWallet().balance());

                TravelPass pass = a.buyPass(p4, PassType.DAY);
                BookingTests.assertMoney("400.00", p4.getWallet().balance());
                Assert.assertEquals(LocalDateTime.of(2026, 12, 2, 6, 0), pass.getValidTo(), "pass end");

                Ticket t5 = a.book(p5, journey(leg(a, "TRAM1", "OLDTOWN", "MARKET", "3", 9, D)));
                BookingTests.assertMoney("0.00", t5.getTotalPaid());
                Assert.assertEquals("NO-CHARGE", t5.getPaymentReference(), "free ride");

                clock.set(TEN);
                Ticket cancelled = a.cancel(t2.getId(), "P002");
                BookingTests.assertMoney("21.60", cancelled.getRefundAmount());
                BookingTests.assertMoney("494.60", p2.getWallet().balance());

                Map<String, String> before = new HashMap<>();
                for (Ticket ticket : a.tickets().findAll()) {
                    before.put(ticket.getId(), describe(ticket));
                }
                List<String> expectedTickets = describeAll(a);

                ServiceRegistry b = ServiceRegistry.create(directory, clock);
                LoadReport report = b.loadReport();
                Assert.assertEquals(0, report.warnings().size(), "warnings: " + report.warnings());
                BookingTests.assertMoney("490.00",
                        b.findPassenger("P001").orElseThrow().getWallet().balance());
                BookingTests.assertMoney("494.60",
                        b.findPassenger("P002").orElseThrow().getWallet().balance());
                BookingTests.assertMoney("492.50",
                        b.findPassenger("P003").orElseThrow().getWallet().balance());
                BookingTests.assertMoney("400.00",
                        b.findPassenger("P004").orElseThrow().getWallet().balance());
                BookingTests.assertMoney("500.00",
                        b.findPassenger("P005").orElseThrow().getWallet().balance());

                Assert.assertEquals(4, b.tickets().findAll().size(), "four tickets");
                Assert.assertEquals(expectedTickets, describeAll(b), "tickets identical");
                Assert.assertEquals(before.size(), expectedTickets.size(), "snapshot size");

                Assert.assertEquals(1, b.passes().findAll().size(), "one pass");
                Assert.assertEquals(pass.getValidFrom(), b.passes().findAll().get(0).getValidFrom(),
                        "pass start");
                Assert.assertEquals(pass.getValidTo(), b.passes().findAll().get(0).getValidTo(),
                        "pass end");

                List<Transaction> transactions = b.transactions().findAll();
                Assert.assertEquals(5, transactions.size(), "four charges plus one refund");
                int charges = 0;
                int refunds = 0;
                for (Transaction transaction : transactions) {
                    if (transaction.getKind() == TransactionKind.CHARGE) {
                        charges++;
                    } else {
                        refunds++;
                        Assert.assertEquals(PaymentStatus.REFUNDED, transaction.getStatus(),
                                "wallet refund settles");
                    }
                }
                Assert.assertEquals(4, charges, "charges");
                Assert.assertEquals(1, refunds, "refunds");

                Assert.assertEquals(38, b.vehicleService().availableCount(
                        b.graph().requireRoute("BUS101"), D), "bus seats restored");
                Assert.assertEquals(300, b.vehicleService().availableCount(
                        b.graph().requireRoute("RED"), D), "metro seats restored");
                Assert.assertEquals(29, b.vehicleService().availableCount(
                        b.graph().requireRoute("TRAM1"), D), "tram seat restored");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Ids resume above the loaded maximum and cancels work after restart", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry a = ServiceRegistry.create(directory, clock);
                Passenger p1 = a.findPassenger("P001").orElseThrow();
                Ticket t1 = a.book(p1, journey(leg(a, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                a.buyPass(a.findPassenger("P004").orElseThrow(), PassType.DAY);

                clock.set(TEN);
                ServiceRegistry b = ServiceRegistry.create(directory, clock);
                int highestTicket = highestNumber(b.tickets().findAll().stream()
                        .map(Ticket::getId).toList(), 4);
                int highestTransaction = highestNumber(b.transactions().findAll().stream()
                        .map(Transaction::getId).toList(), 4);
                Ticket resumed = b.book(b.findPassenger("P002").orElseThrow(),
                        journey(leg(b, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                Assert.assertEquals(String.format("TKT-%06d", highestTicket + 1), resumed.getId(),
                        "ticket id resumes above the loaded maximum");
                Assert.assertEquals(2, resumed.getAllocations().get(0).getSeatNumber().intValue(), "next seat");

                String lastCharge = b.transactions().findAll().get(b.transactions().findAll().size() - 1)
                        .getId();
                Assert.assertEquals(String.format("TXN-%06d", highestTransaction + 1), lastCharge,
                        "transaction id resumes");

                int highestPass = highestNumber(b.passes().findAll().stream()
                        .map(TravelPass::getId).toList(), 5);
                TravelPass nextPass = b.buyPass(b.findPassenger("P005").orElseThrow(), PassType.DAY);
                Assert.assertEquals(String.format("PASS-%06d", highestPass + 1), nextPass.getId(),
                        "pass id resumes");
                Assert.assertEquals("P006",
                        b.registerPassenger("Nisha", 31, netlink.model.PassengerCategory.ADULT).getId(),
                        "passenger id resumes");

                Ticket cancelled = b.cancel(t1.getId(), "P001");
                BookingTests.assertMoney("9.00", cancelled.getRefundAmount());
                BookingTests.assertMoney("499.00",
                        b.findPassenger("P001").orElseThrow().getWallet().balance());
                Ticket afterCancel = b.book(b.findPassenger("P003").orElseThrow(),
                        journey(leg(b, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                Assert.assertEquals(1, afterCancel.getAllocations().get(0).getSeatNumber().intValue(),
                        "seat 1 is free again");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Refund caps survive a restart", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry a = ServiceRegistry.create(directory, clock);
                Passenger p2 = a.findPassenger("P002").orElseThrow();
                Ticket ticket = a.book(p2, journey(leg(a, "RED", "AIRPORT", "TECHPARK", "6", 12, D)));
                clock.set(TEN);
                a.cancel(ticket.getId(), "P002");
                String original = a.transactions().findAll().get(0).getId();

                ServiceRegistry b = ServiceRegistry.create(directory, clock);
                Assert.assertThrows(PaymentFailedException.class,
                        () -> b.payments().refund(original, new BigDecimal("5.41")), "over the cap");
                b.payments().refund(original, new BigDecimal("5.40"));
                BookingTests.assertMoney("500.00",
                        b.findPassenger("P002").orElseThrow().getWallet().balance());
                Assert.assertThrows(PaymentFailedException.class,
                        () -> b.payments().refund(original, new BigDecimal("0.01")), "cap exhausted");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Card numbers never reach disk and a saved card becomes WALLET", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry a = ServiceRegistry.create(directory, clock);
                a.setPaymentMethod("P001", PaymentType.CARD, "4111111111111111");
                Passenger p1 = a.findPassenger("P001").orElseThrow();
                Ticket ticket = a.book(p1, journey(leg(a, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                clock.set(TEN);
                Ticket cancelled = a.cancel(ticket.getId(), "P001");
                Assert.assertEquals(PaymentStatus.REFUND_PENDING,
                        a.transactions().findAll().get(1).getStatus(), "card refund pending");

                try (Stream<Path> listing = Files.list(directory)) {
                    for (Path file : listing.toList()) {
                        Assert.assertTrue(!Files.readString(file).contains("4111111111111111"),
                                file.getFileName() + " leaks the card number");
                    }
                }
                Assert.assertTrue(Files.readString(directory.resolve("transactions.csv"))
                        .contains("****1111"), "masked instrument saved");
                Assert.assertTrue(cancelled.getTotalPaid().signum() > 0, "paid something");

                ServiceRegistry b = ServiceRegistry.create(directory, clock);
                Assert.assertEquals(PaymentType.WALLET, b.payments().savedType("P001"),
                        "card falls back to WALLET");
                String original = null;
                for (Transaction transaction : b.transactions().findAll()) {
                    if (transaction.getKind() == TransactionKind.CHARGE) {
                        original = transaction.getId();
                    }
                }
                b.payments().refund(original, new BigDecimal("1.00"));
                Assert.assertEquals(PaymentStatus.REFUND_PENDING,
                        b.transactions().findAll().get(b.transactions().findAll().size() - 1).getStatus(),
                        "restored card can still refund");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("UPI saved method survives a restart and keeps charging by UPI", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry a = ServiceRegistry.create(directory, clock);
                a.setPaymentMethod("P002", PaymentType.UPI, "vinay@okbank");
                Passenger p2 = a.findPassenger("P002").orElseThrow();
                a.book(p2, journey(leg(a, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                BookingTests.assertMoney("500.00", p2.getWallet().balance());
                Assert.assertEquals(PaymentType.UPI, a.transactions().findAll().get(0).getType(), "UPI charge");

                ServiceRegistry b = ServiceRegistry.create(directory, clock);
                Assert.assertEquals(PaymentType.UPI, b.payments().savedType("P002"), "UPI restored");
                b.book(b.findPassenger("P002").orElseThrow(),
                        journey(leg(b, "BUS101", "CENTRAL", "MARKET", "2", 8, D)));
                Assert.assertEquals(PaymentType.UPI,
                        b.transactions().findAll().get(1).getType(), "still charges by UPI");
                Assert.assertEquals(0, b.loadReport().warnings().size(), "clean reload");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Corrupt rows are skipped with file:line warnings and valid rows survive", () -> {
            Path directory = tempDir();
            try {
                Files.writeString(directory.resolve("passengers.csv"), String.join("\n",
                        "id,name,age,category,walletBalance,savedPaymentType,upiId",
                        "P001,Arjun,28,ADULT,500.00,WALLET,",
                        "BADROW,too,few",
                        "P002,Meera,abc,ADULT,500.00,WALLET,",
                        "P003,Kiran,20,ALIEN,500.00,WALLET,",
                        "P004,Lakshmi,67,SENIOR,-5.00,WALLET,",
                        "P005,Tara,4,CHILD,500.00,WALLET,",
                        "P001,Duplicate,30,ADULT,500.00,WALLET,",
                        "\"unbalanced,ADULT"), StandardCharsets.UTF_8);
                Files.writeString(directory.resolve("tickets.csv"), String.join("\n",
                        "id,passengerId,totalPaid,paymentReference,status,bookedAt,cancelledAt,refundAmount",
                        "TKT-000001,P001,10.00,TXN-000001,CONFIRMED,2026-12-01T06:00,,",
                        "TKT-000002,P001,10.00"), StandardCharsets.UTF_8);
                Files.writeString(directory.resolve("ticket_legs.csv"), String.join("\n",
                        "ticketId,legIndex,routeId,fromStopId,toStopId,distanceKm,travelMinutes,departure,paidFare,vehicleId,seats",
                        "TKT-000001,0,MISSINGLINE,CENTRAL,MARKET,2,8,2026-12-01T12:00,10.00,BUS101,1",
                        "TKT-999999,0,BUS101,CENTRAL,MARKET,2,8,2026-12-01T12:00,10.00,BUS101,1"),
                        StandardCharsets.UTF_8);

                MutableClock clock = new MutableClock(T0);
                ServiceRegistry registry = ServiceRegistry.create(directory, clock);
                LoadReport report = registry.loadReport();
                Assert.assertEquals(2, registry.passengerService().all().size(), "valid passengers only");
                Assert.assertTrue(report.warnings().size() >= 6, "warnings: " + report.warnings());
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("passengers.csv:3")),
                        "column warning with line number");
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("passengers.csv:4")),
                        "age warning");
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("passengers.csv:5")),
                        "category warning");
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("passengers.csv:6")),
                        "balance warning");
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("passengers.csv:8")),
                        "duplicate warning");
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("passengers.csv:9")),
                        "quote warning");
                Assert.assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("tickets.csv:3")),
                        "truncated ticket row");
                Assert.assertTrue(report.warnings().stream().anyMatch(
                        w -> w.startsWith("ticket_legs.csv:2")), "missing route warning");
                Assert.assertTrue(report.warnings().stream().anyMatch(
                        w -> w.startsWith("ticket_legs.csv:3")), "orphan leg warning");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("A data path that is a regular file is rejected by name", () -> {
            Path directory = tempDir();
            try {
                Path file = directory.resolve("not-a-dir.txt");
                Files.writeString(file, "x", StandardCharsets.UTF_8);
                PersistenceException failure = Assert.assertThrows(PersistenceException.class,
                        () -> ServiceRegistry.create(file, new MutableClock(T0)), "file instead of folder");
                Assert.assertTrue(failure.getMessage().contains("not-a-dir.txt"),
                        "message names the path: " + failure.getMessage());
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("A header-only file loads empty without warnings", () -> {
            Path directory = tempDir();
            try {
                Files.writeString(directory.resolve("passengers.csv"),
                        "id,name,age,category,walletBalance,savedPaymentType,upiId",
                        StandardCharsets.UTF_8);
                ServiceRegistry registry = ServiceRegistry.create(directory, new MutableClock(T0));
                Assert.assertEquals(0, registry.passengerService().all().size(), "no passengers");
                Assert.assertEquals(0, registry.loadReport().count("passengers.csv"), "count zero");
                Assert.assertEquals(0, registry.loadReport().warnings().size(), "no warnings");
            } finally {
                deleteTree(directory);
            }
        });

        TestRunner.check("Concurrent registration and top-ups persist without partial files", () -> {
            Path directory = tempDir();
            try {
                MutableClock clock = new MutableClock(T0);
                ServiceRegistry registry = ServiceRegistry.create(directory, clock);
                int threads = 20;
                ExecutorService pool = Executors.newFixedThreadPool(threads);
                CountDownLatch gate = new CountDownLatch(1);
                List<Future<?>> futures = new ArrayList<>();
                try {
                    for (int index = 0; index < threads; index++) {
                        final int id = index;
                        futures.add(pool.submit(() -> {
                            gate.await(5, TimeUnit.SECONDS);
                            registry.registerPassenger("Racer " + id, 30,
                                    netlink.model.PassengerCategory.ADULT);
                            return null;
                        }));
                    }
                    for (int index = 0; index < threads; index++) {
                        futures.add(pool.submit(() -> {
                            gate.await(5, TimeUnit.SECONDS);
                            registry.topUp("P001", BigDecimal.ONE);
                            return null;
                        }));
                    }
                    gate.countDown();
                    for (Future<?> future : futures) {
                        future.get(60, TimeUnit.SECONDS);
                    }
                } finally {
                    pool.shutdownNow();
                }
                Assert.assertEquals(25, registry.passengerService().all().size(), "P006..P025");
                BookingTests.assertMoney("520.00",
                        registry.findPassenger("P001").orElseThrow().getWallet().balance());

                ServiceRegistry reloaded = ServiceRegistry.create(directory, clock);
                Assert.assertEquals(25, reloaded.passengerService().all().size(), "all persisted");
                BookingTests.assertMoney("520.00",
                        reloaded.findPassenger("P001").orElseThrow().getWallet().balance());
                Assert.assertEquals(0, reloaded.loadReport().warnings().size(),
                        "warnings: " + reloaded.loadReport().warnings());
            } finally {
                deleteTree(directory);
            }
        });
    }

}
