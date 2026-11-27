// Role: Common contract for every domain object stored in a repository.
// Inputs: Nothing; implemented by Passenger, Stop, Route, Vehicle and later Ticket/Pass.
// Output: A stable String id used as the repository key.
// Threats: Duplicate or blank ids colliding in ConcurrentHashMap-backed stores.
// Stack: java.lang.String
package netlink.model.contract;

public interface Identifiable {

    String getId();
}
