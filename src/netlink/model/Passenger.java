// Role: A registered NetLink passenger with identity, age and fare category.
// Inputs: id, name, age, PassengerCategory; wallet arrives in Phase 5.
// Output: Immutable passenger object with validated fields and id-based equality.
// Threats: Blank ids, negative/absurd ages, null category, mutable state shared across threads.
// Stack: java.lang.Objects, netlink.model.contract.Identifiable, netlink.exception.ValidationException
package netlink.model;

import java.util.Objects;

import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;

public final class Passenger implements Identifiable {

    private final String id;
    private final String name;
    private final int age;
    private final PassengerCategory category;

    public Passenger(String id, String name, int age, PassengerCategory category) throws ValidationException {
        this.id = Validation.requireText(id, "passenger id");
        this.name = Validation.requireText(name, "passenger name");
        this.age = Validation.requireNonNegative(age, "passenger age");
        this.category = Validation.requireNonNull(category, "passenger category");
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
