// Role: Thread-safe prepaid wallet with an invariant of a never-negative balance.
// Inputs: Amounts for topUp, credit (refund path) and debit; each non-null, positive, at most 2 decimals.
// Output: The new balance; debit throws InsufficientBalanceException without touching the balance.
// Threats: Races allowing a negative balance, sub-paisa amounts, partial debit, null amounts.
// Stack: java.math.BigDecimal, java.util.concurrent.locks.ReentrantLock, netlink.exception.InsufficientBalanceException, netlink.exception.ValidationException
package netlink.payment;

import java.math.BigDecimal;
import java.util.concurrent.locks.ReentrantLock;

import netlink.exception.InsufficientBalanceException;
import netlink.exception.ValidationException;

public final class WalletAccount {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ReentrantLock lock = new ReentrantLock();
    private BigDecimal balance;

    public WalletAccount() {
        this.balance = ZERO;
    }

    public WalletAccount(BigDecimal openingBalance) throws ValidationException {
        if (openingBalance == null) {
            throw new ValidationException("opening balance must not be null");
        }
        if (openingBalance.signum() < 0) {
            throw new ValidationException("opening balance must not be negative, got " + openingBalance);
        }
        if (openingBalance.stripTrailingZeros().scale() > 2) {
            throw new ValidationException("opening balance must have at most 2 decimals, got " + openingBalance);
        }
        this.balance = openingBalance.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public BigDecimal topUp(BigDecimal amount) throws ValidationException {
        BigDecimal accepted = requireAmount(amount, "top-up amount");
        lock.lock();
        try {
            balance = balance.add(accepted);
            return balance;
        } finally {
            lock.unlock();
        }
    }

    /** Refund path: adds money without the top-up wording, same validation. */
    public BigDecimal credit(BigDecimal amount) throws ValidationException {
        BigDecimal accepted = requireAmount(amount, "credit amount");
        lock.lock();
        try {
            balance = balance.add(accepted);
            return balance;
        } finally {
            lock.unlock();
        }
    }

    public BigDecimal debit(BigDecimal amount) throws ValidationException, InsufficientBalanceException {
        BigDecimal accepted = requireAmount(amount, "debit amount");
        lock.lock();
        try {
            if (balance.compareTo(accepted) < 0) {
                throw new InsufficientBalanceException("wallet balance " + balance
                        + " cannot cover a debit of " + accepted);
            }
            balance = balance.subtract(accepted);
            return balance;
        } finally {
            lock.unlock();
        }
    }

    public BigDecimal balance() {
        lock.lock();
        try {
            return balance;
        } finally {
            lock.unlock();
        }
    }

    private static BigDecimal requireAmount(BigDecimal amount, String field) throws ValidationException {
        if (amount == null) {
            throw new ValidationException(field + " must not be null");
        }
        if (amount.signum() <= 0) {
            throw new ValidationException(field + " must be positive, got " + amount);
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new ValidationException(field + " must have at most 2 decimals, got " + amount);
        }
        return amount;
    }
}
