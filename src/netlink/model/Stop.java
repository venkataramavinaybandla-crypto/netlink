// Role: A named halt in the transport network.
// Inputs: id and display name.
// Output: Immutable stop with validated fields and id-based equality for route adjacency.
// Threats: Blank ids/names, duplicate stops in a route, equality by reference breaking adjacency checks.
// Stack: java.util.Objects, netlink.model.contract.Identifiable, netlink.exception.ValidationException
package netlink.model;

import java.util.Objects;

import netlink.exception.ValidationException;
import netlink.model.contract.Identifiable;

public final class Stop implements Identifiable {

    private final String id;
    private final String name;

    public Stop(String id, String name) throws ValidationException {
        this.id = Validation.requireText(id, "stop id");
        this.name = Validation.requireText(name, "stop name");
    }

    @Override
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Stop)) {
            return false;
        }
        return id.equals(((Stop) other).id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return name;
    }
}
