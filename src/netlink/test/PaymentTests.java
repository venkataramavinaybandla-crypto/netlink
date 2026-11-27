// Role: Verifies wallet invariants, UPI/card validation, masking, refund caps and payment failures.
// Inputs: MutableClock at 2026-12-01T06:00, hand-built passengers with wallets, fresh repositories.
// Output: PASS/FAIL cases recorded in TestRunner.
// Threats: Flaky thread counts, masked data leaking a PAN, refund caps drifting, swallowed declines.
// Stack: java.lang.reflect.Field, java.math.BigDecimal, java.time.LocalDateTime, java.util.ArrayList, java.util.List, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.Future, java.util.concurrent.TimeUnit, java.util.concurrent.atomic.AtomicInteger, netlink.exception.InsufficientBalanceException, netlink.exception.PaymentFailedException, netlink.exception.ValidationException, netlink.model.Passenger, netlink.model.PassengerCategory, netlink.model.PaymentStatus, netlink.model.PaymentType, netlink.model.Transaction, netlink.model.TransactionKind, netlink.payment.CardPayment, netlink.payment.PaymentFactory, netlink.payment.PaymentMethod, netlink.payment.PaymentService, netlink.payment.UpiPayment, netlink.payment.WalletAccount, netlink.repository.TransactionRepository
package netlink.test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.exception.InsufficientBalanceException;
import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Passenger;
import netlink.model.PassengerCategory;
import netlink.model.PaymentStatus;
import netlink.model.PaymentType;
import netlink.model.Transaction;
import netlink.model.TransactionKind;
import netlink.payment.CardPayment;
import netlink.payment.PaymentFactory;
import netlink.payment.PaymentMethod;
import netlink.payment.PaymentService;
import netlink.payment.UpiPayment;
import netlink.payment.WalletAccount;
import netlink.repository.TransactionRepository;

public final class PaymentTests {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 6, 0);

    private PaymentTests() {
    }

    static Passenger walletPassenger(String id, String balance) throws Exception {
        return new Passenger(id, "Wallet " + id, 30, PassengerCategory.ADULT, new BigDecimal(balance));
    }

    private static void assertNoFullCard(Object target, String fullNumber) throws Exception {
        for (Field field : target.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            Object value = field.get(target);
            if (value != null && value.toString().contains(fullNumber)) {
                throw new AssertionError(target.getClass().getSimpleName() + "." + field.getName()
                        + " leaks the card number");
            }
        }
        Assert.assertTrue(!target.toString().contains(fullNumber),
                target.getClass().getSimpleName() + ".toString leaks the card number");
    }

    public static void run() {
        TestRunner.check("Wallet starts at 0.00, tops up, credits and rejects bad amounts", () -> {
            WalletAccount wallet = new WalletAccount();
            BookingTests.assertMoney("0.00", wallet.balance());
            BookingTests.assertMoney("100.00", wallet.topUp(new BigDecimal("100.00")));
            Assert.assertThrows(ValidationException.class, () -> wallet.topUp(BigDecimal.ZERO), "zero");
            Assert.assertThrows(ValidationException.class,
                    () -> wallet.topUp(new BigDecimal("-5")), "negative");
            Assert.assertThrows(ValidationException.class, () -> wallet.topUp(null), "null");
            Assert.assertThrows(ValidationException.class,
                    () -> wallet.topUp(new BigDecimal("10.005")), "three decimals");
            Assert.assertThrows(InsufficientBalanceException.class,
                    () -> wallet.debit(new BigDecimal("100.01")), "over-balance debit");
            BookingTests.assertMoney("100.00", wallet.balance());
            BookingTests.assertMoney("110.00", wallet.credit(new BigDecimal("10.00")));
        });

        TestRunner.check("50 threads top up 1.00 each and 50 debits of 10.00 cap at the balance", () -> {
            WalletAccount wallet = new WalletAccount();
            runThreads(50, () -> wallet.topUp(BigDecimal.ONE));
            BookingTests.assertMoney("50.00", wallet.balance());

            WalletAccount funded = new WalletAccount(new BigDecimal("100.00"));
            AtomicInteger debits = new AtomicInteger();
            AtomicInteger refused = new AtomicInteger();
            runThreads(50, () -> {
                try {
                    funded.debit(new BigDecimal("10.00"));
                    debits.incrementAndGet();
                } catch (InsufficientBalanceException expected) {
                    refused.incrementAndGet();
                }
            });
            Assert.assertEquals(10, debits.get(), "successful debits");
            Assert.assertEquals(40, refused.get(), "refused debits");
            BookingTests.assertMoney("0.00", funded.balance());
        });

        TestRunner.check("UPI ids are validated", () -> {
            MutableClock clock = new MutableClock(T0);
            new UpiPayment("vinay@okbank", clock);
            new UpiPayment("a.b-c_1@upi", clock);
            for (String invalid : new String[] {"vinay", "@bank", "vinay@", "vi nay@bank", "a@b@c"}) {
                Assert.assertThrows(ValidationException.class, () -> new UpiPayment(invalid, clock), invalid);
            }
        });

        TestRunner.check("Cards need 16 digits and Luhn; only the last 4 survive", () -> {
            MutableClock clock = new MutableClock(T0);
            CardPayment spaced = new CardPayment("4111 1111 1111 1111", clock);
            Assert.assertEquals("1111", spaced.getLast4(), "last 4");
            CardPayment dashed = new CardPayment("5555-5555-5555-4444", clock);
            Assert.assertEquals("4444", dashed.getLast4(), "last 4");
            Assert.assertThrows(ValidationException.class,
                    () -> new CardPayment("4111111111111112", clock), "luhn failure");
            Assert.assertThrows(ValidationException.class,
                    () -> new CardPayment("411111111111111", clock), "15 digits");
            Assert.assertThrows(ValidationException.class,
                    () -> new CardPayment("41111111111111111", clock), "17 digits");
            Assert.assertThrows(ValidationException.class,
                    () -> new CardPayment("41111111111111aa", clock), "letters");

            Passenger passenger = walletPassenger("P-CARD", "0.00");
            Transaction charge = spaced.pay(new BigDecimal("10.00"), passenger);
            assertNoFullCard(spaced, "4111111111111111");
            assertNoFullCard(charge, "4111111111111111");
        });

        TestRunner.check("Wallet charge and capped refunds move money and link transactions", () -> {
            MutableClock clock = new MutableClock(T0);
            TransactionRepository repository = new TransactionRepository();
            PaymentService service = new PaymentService(repository, clock);
            Passenger passenger = walletPassenger("P-WALLET", "500.00");

            String reference = service.charge(passenger, new BigDecimal("10.00"));
            Assert.assertTrue(reference.startsWith("TXN-"), "reference is a transaction id");
            BookingTests.assertMoney("490.00", passenger.getWallet().balance());
            Assert.assertEquals(1, repository.findByPassenger("P-WALLET").size(), "one charge saved");
            Assert.assertEquals(PaymentStatus.SUCCESS,
                    repository.findById(reference).orElseThrow().getStatus(), "charge status");

            service.refund(reference, new BigDecimal("9.00"));
            BookingTests.assertMoney("499.00", passenger.getWallet().balance());
            List<Transaction> afterFirst = repository.findByPassenger("P-WALLET");
            Assert.assertEquals(2, afterFirst.size(), "refund saved");
            Transaction refund = afterFirst.get(1);
            Assert.assertEquals(TransactionKind.REFUND, refund.getKind(), "refund kind");
            Assert.assertEquals(PaymentStatus.REFUNDED, refund.getStatus(), "wallet refund settles");
            Assert.assertEquals(reference, refund.getLinkedTransactionId(), "linked to the charge");

            service.refund(reference, new BigDecimal("1.00"));
            BookingTests.assertMoney("500.00", passenger.getWallet().balance());
            Assert.assertThrows(PaymentFailedException.class,
                    () -> service.refund(reference, new BigDecimal("0.01")), "over-refund");
            Assert.assertThrows(ValidationException.class,
                    () -> service.refund("TXN-999999", new BigDecimal("1.00")), "unknown reference");
            Assert.assertThrows(ValidationException.class,
                    () -> service.refund(reference, BigDecimal.ZERO), "zero refund");
        });

        TestRunner.check("UPI and card refunds are REFUND_PENDING and leave the wallet untouched", () -> {
            MutableClock clock = new MutableClock(T0);
            TransactionRepository repository = new TransactionRepository();
            PaymentService uPI = new PaymentService(repository, clock);
            Passenger upiPassenger = walletPassenger("P-UPI", "500.00");
            uPI.setMethod("P-UPI", new UpiPayment("vinay@okbank", clock));
            String upiReference = uPI.charge(upiPassenger, new BigDecimal("20.00"));
            uPI.refund(upiReference, new BigDecimal("5.00"));
            List<Transaction> upiTransactions = repository.findByPassenger("P-UPI");
            Assert.assertEquals(PaymentStatus.REFUND_PENDING, upiTransactions.get(1).getStatus(),
                    "UPI refund pending");
            BookingTests.assertMoney("500.00", upiPassenger.getWallet().balance());

            TransactionRepository cardRepository = new TransactionRepository();
            PaymentService card = new PaymentService(cardRepository, clock);
            Passenger cardPassenger = walletPassenger("P-CARD2", "500.00");
            card.setMethod("P-CARD2", new CardPayment("4111111111111111", clock));
            String cardReference = card.charge(cardPassenger, new BigDecimal("20.00"));
            card.refund(cardReference, new BigDecimal("5.00"));
            Assert.assertEquals(PaymentStatus.REFUND_PENDING,
                    cardRepository.findByPassenger("P-CARD2").get(1).getStatus(), "card refund pending");
            BookingTests.assertMoney("500.00", cardPassenger.getWallet().balance());
        });

        TestRunner.check("A declined wallet charge records FAILED and keeps the balance", () -> {
            MutableClock clock = new MutableClock(T0);
            TransactionRepository repository = new TransactionRepository();
            PaymentService service = new PaymentService(repository, clock);
            Passenger passenger = walletPassenger("P-BROKE", "5.00");

            PaymentFailedException failure = Assert.assertThrows(PaymentFailedException.class,
                    () -> service.charge(passenger, new BigDecimal("10.00")), "insufficient wallet");
            Assert.assertTrue(failure.getCause() instanceof InsufficientBalanceException,
                    "cause is InsufficientBalanceException, got " + failure.getCause());
            BookingTests.assertMoney("5.00", passenger.getWallet().balance());
            List<Transaction> recorded = repository.findByPassenger("P-BROKE");
            Assert.assertEquals(1, recorded.size(), "one failed transaction");
            Assert.assertEquals(PaymentStatus.FAILED, recorded.get(0).getStatus(), "failed status");
        });

        TestRunner.check("PaymentFactory serves registered creators and rejects unregistered types", () -> {
            MutableClock clock = new MutableClock(T0);
            PaymentFactory factory = new PaymentFactory();
            Assert.assertThrows(ValidationException.class,
                    () -> factory.create(PaymentType.UPI, "bad-id", clock), "bad credential");

            Assert.assertThrows(ValidationException.class,
                    () -> new PaymentFactory(false).create(PaymentType.UPI, "vinay@okbank", clock),
                    "unregistered type");

            Transaction fixed = new Transaction("P-CUSTOM", new BigDecimal("1.00"), PaymentType.WALLET,
                    TransactionKind.CHARGE, PaymentStatus.SUCCESS, T0, "CUSTOM", null, "CUSTOM");
            PaymentMethod custom = new PaymentMethod() {
                @Override
                public Transaction pay(BigDecimal amount, Passenger passenger) {
                    return fixed;
                }

                @Override
                public Transaction refund(Transaction original, BigDecimal amount) {
                    return original;
                }

                @Override
                public PaymentType type() {
                    return PaymentType.WALLET;
                }

                @Override
                public String maskedInstrument() {
                    return "CUSTOM";
                }
            };
            factory.register(PaymentType.WALLET, (credential, paymentClock) -> custom);
            Assert.assertTrue(factory.create(PaymentType.WALLET, null, clock) == custom,
                    "registered creator wins");
            Assert.assertTrue(factory.isRegistered(PaymentType.WALLET), "wallet registered");
        });
    }

    private interface WalletAction {
        void run() throws Exception;
    }

    private static void runThreads(int threads, WalletAction action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < threads; index++) {
                futures.add(pool.submit(() -> {
                    gate.await(5, TimeUnit.SECONDS);
                    action.run();
                    return null;
                }));
            }
            gate.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
