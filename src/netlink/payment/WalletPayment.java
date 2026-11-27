// Role: Wallet payment method that debits the passenger wallet on pay and credits it on refund.
// Inputs: A Clock, and the amount/passenger per payment; refunds use the original transaction's passenger.
// Output: CHARGE/SUCCESS on pay, REFUND/REFUNDED on refund, with instantly restored balance.
// Threats: Negative balance, refund to an unknown wallet, losing the InsufficientBalance cause, non-atomic debit.
// Stack: java.math.BigDecimal, java.time.Clock, java.time.LocalDateTime, java.util.Map, java.util.concurrent.ConcurrentHashMap, java.util.function.Function, netlink.model.Passenger, netlink.model.PaymentStatus, netlink.model.PaymentType, netlink.model.Transaction, netlink.model.TransactionKind, netlink.payment.WalletAccount, netlink.exception.InsufficientBalanceException, netlink.exception.PaymentFailedException, netlink.exception.ValidationException
package netlink.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import netlink.exception.InsufficientBalanceException;
import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Passenger;
import netlink.model.PaymentStatus;
import netlink.model.PaymentType;
import netlink.model.Transaction;
import netlink.model.TransactionKind;

public final class WalletPayment implements PaymentMethod {

    public static final String MASK = "WALLET";

    private final Clock clock;
    private final Function<String, WalletAccount> walletResolver;
    private final Map<String, WalletAccount> knownWallets = new ConcurrentHashMap<>();

    public WalletPayment(Clock clock) {
        this(clock, passengerId -> null);
    }

    /** Restored/registry use: resolves a passenger's wallet by id when the method has never seen them. */
    public WalletPayment(Clock clock, Function<String, WalletAccount> walletResolver) {
        if (clock == null || walletResolver == null) {
            throw new IllegalArgumentException("a wallet payment needs a clock and a wallet resolver");
        }
        this.clock = clock;
        this.walletResolver = walletResolver;
    }

    @Override
    public Transaction pay(BigDecimal amount, Passenger passenger) throws PaymentFailedException {
        if (amount == null || amount.signum() <= 0) {
            throw new PaymentFailedException("wallet charge amount must be positive, got " + amount);
        }
        if (passenger == null) {
            throw new PaymentFailedException("a wallet charge needs a passenger");
        }
        WalletAccount wallet = passenger.getWallet();
        knownWallets.putIfAbsent(passenger.getId(), wallet);
        try {
            wallet.debit(amount);
        } catch (InsufficientBalanceException insufficient) {
            throw new PaymentFailedException("wallet cannot cover " + amount, insufficient);
        } catch (ValidationException invalid) {
            throw new PaymentFailedException("invalid wallet debit of " + amount, invalid);
        }
        return build(passenger.getId(), amount, TransactionKind.CHARGE, PaymentStatus.SUCCESS, null);
    }

    @Override
    public Transaction refund(Transaction original, BigDecimal amount) throws PaymentFailedException {
        if (amount == null || amount.signum() <= 0) {
            throw new PaymentFailedException("wallet refund amount must be positive, got " + amount);
        }
        if (original == null) {
            throw new PaymentFailedException("a wallet refund needs the original transaction");
        }
        WalletAccount wallet = walletFor(original.getPassengerId());
        if (wallet == null) {
            throw new PaymentFailedException("no wallet known for passenger " + original.getPassengerId());
        }
        try {
            wallet.credit(amount);
        } catch (ValidationException invalid) {
            throw new PaymentFailedException("invalid wallet credit of " + amount, invalid);
        }
        return build(original.getPassengerId(), amount, TransactionKind.REFUND, PaymentStatus.REFUNDED,
                original.getId());
    }

    private WalletAccount walletFor(String passengerId) {
        WalletAccount known = knownWallets.get(passengerId);
        if (known != null) {
            return known;
        }
        WalletAccount resolved = walletResolver.apply(passengerId);
        if (resolved != null) {
            knownWallets.putIfAbsent(passengerId, resolved);
        }
        return resolved;
    }

    @Override
    public PaymentType type() {
        return PaymentType.WALLET;
    }

    @Override
    public String maskedInstrument() {
        return MASK;
    }

    private Transaction build(String passengerId, BigDecimal amount, TransactionKind kind,
            PaymentStatus status, String linkedId) throws PaymentFailedException {
        try {
            return new Transaction(passengerId, amount, PaymentType.WALLET, kind, status,
                    LocalDateTime.now(clock), MASK, linkedId, MASK);
        } catch (ValidationException failure) {
            throw new PaymentFailedException("could not record the wallet " + kind, failure);
        }
    }

    @Override
    public String toString() {
        return "WalletPayment[]";
    }
}
