// Role: Ticket store adding passenger-scoped lookups on top of the generic repository.
// Inputs: Ticket entities, ticket ids and passenger ids.
// Output: Saved tickets, Optional lookups, and the tickets belonging to one passenger.
// Threats: Filters that miss tickets, passenger id typos silently returning an empty list, map leaks.
// Stack: java.util.ArrayList, java.util.List, netlink.model.Ticket, netlink.repository.InMemoryRepository
package netlink.repository;

import java.util.ArrayList;
import java.util.List;

import netlink.model.Ticket;

public final class TicketRepository extends InMemoryRepository<Ticket> {

    public List<Ticket> findByPassenger(String passengerId) {
        if (passengerId == null) {
            return List.of();
        }
        List<Ticket> matches = new ArrayList<>();
        for (Ticket ticket : findAll()) {
            if (passengerId.equals(ticket.getPassengerId())) {
                matches.add(ticket);
            }
        }
        return List.copyOf(matches);
    }
}
