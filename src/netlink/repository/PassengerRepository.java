// Role: Passenger store; findAll already returns rows sorted by id from the base repository.
// Inputs: Passenger entities and passenger ids.
// Output: Saved passengers, Optional lookups, and an id-sorted list of every passenger.
// Threats: Duplicate ids overwriting a wallet, unsorted output breaking CSV determinism, stale rows after reload.
// Stack: netlink.model.Passenger, netlink.repository.InMemoryRepository
package netlink.repository;

import netlink.model.Passenger;

public final class PassengerRepository extends InMemoryRepository<Passenger> {
}
