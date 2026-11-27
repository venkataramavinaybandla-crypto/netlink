// Role: A registered NetLink passenger with identity, fare category and a prepaid wallet.
// Inputs: id, name, age, PassengerCategory, and an optional opening wallet balance.
// Output: A passenger object with validated fields, id-based equality and a thread-safe WalletAccount.
// Threats: Blank ids, negative/absurd ages, null category, negative opening balance, shared wallet races.
// Stack: java.math.BigDecimal, java.util.Objects, netlink.payment.WalletAccount, netlink.model.contract.Identifiable, netlink.exception.ValidationException
package netlink.model;

import java.math.BigDecimal;
import java.util.Objects;

import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;
import netlink.payment.WalletAccount;

public final class Passenger implements Identifiable {

    private final String id;
    private final String name;
    private final int age;
    private final PassengerCategory category;
    private final WalletAccount wallet;

    public Passenger(String id, String name, int age, PassengerCategory category) throws ValidationException {
        this(id, name, age, category, BigDecimal.ZERO);
    }

    public Passenger(String id, String name, int age, PassengerCategory category,
            BigDecimal openingBalance) throws ValidationException {
        this.id = Validation.requireText(id, "passenger id");
        this.name = Validation.requireText(name, "passenger name");
        this.age = Validation.requireNonNegative(age, "passenger age");
        this.category = Validation.requireNonNull(category, "passenger category");
        this.wallet = new WalletAccount(Validation.requireNonNull(openingBalance, "passenger opening balance"));
    }

    @Override
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getAge() {
        return age;
    }

    public PassengerCategory getCategory() {
        return category;
    }

    public WalletAccount getWallet() {
        return wallet;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Passenger)) {
            return false;
        }
        return id.equals(((Passenger) other).id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Passenger[" + id + ", " + name + ", age=" + age + ", " + category + "]";
    }
}
