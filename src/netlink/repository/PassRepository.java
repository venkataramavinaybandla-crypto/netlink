// Role: TravelPass store adding passenger-scoped lookups on top of the generic repository.
// Inputs: TravelPass entities, pass ids and passenger ids.
// Output: Saved passes, Optional lookups and the passes of one passenger.
// Threats: Filters that miss expired passes, passenger id typos returning an empty list, lost passes.
// Stack: java.util.ArrayList, java.util.List, netlink.model.TravelPass, netlink.repository.InMemoryRepository
package netlink.repository;

import java.util.ArrayList;
import java.util.List;

import netlink.model.TravelPass;

public final class PassRepository extends InMemoryRepository<TravelPass> {

    public List<TravelPass> findByPassenger(String passengerId) {
        if (passengerId == null) {
            return List.of();
        }
        List<TravelPass> matches = new ArrayList<>();
        for (TravelPass pass : findAll()) {
            if (passengerId.equals(pass.getPassengerId())) {
                matches.add(pass);
            }
        }
        return List.copyOf(matches);
    }
}
