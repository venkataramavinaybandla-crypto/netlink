// Role: Repository contract for Identifiable entities held in memory (Phase 6 adds file backing).
// Inputs: An entity to save, an id to find or delete.
// Output: The saved entity, an Optional lookup, an immutable list of all entities, or a delete flag.
// Threats: Blank ids colliding, null entities overwriting state, exposing the internal map to callers.
// Stack: java.util.Optional, java.util.List, netlink.model.contract.Identifiable
package netlink.repository;

import java.util.List;
import java.util.Optional;

import netlink.model.contract.Identifiable;

public interface Repository<T extends Identifiable> {

    T save(T entity);

    Optional<T> findById(String id);

    List<T> findAll();

    boolean delete(String id);
}
