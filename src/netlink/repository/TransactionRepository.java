// Role: Transaction store adding passenger-scoped lookups on top of the generic repository.
// Inputs: Transaction entities, transaction ids and passenger ids.
// Output: Saved transactions, Optional lookups and the transactions of one passenger.
// Threats: Filters that miss refunds, passenger id typos returning an empty list, lost FAILED records.
// Stack: java.util.ArrayList, java.util.List, netlink.model.Transaction, netlink.repository.InMemoryRepository
package netlink.repository;

import java.util.ArrayList;
import java.util.List;

import netlink.model.Transaction;

public final class TransactionRepository extends InMemoryRepository<Transaction> {

    public List<Transaction> findByPassenger(String passengerId) {
        if (passengerId == null) {
            return List.of();
        }
        List<Transaction> matches = new ArrayList<>();
        for (Transaction transaction : findAll()) {
            if (passengerId.equals(transaction.getPassengerId())) {
                matches.add(transaction);
            }
        }
        return List.copyOf(matches);
    }
}
