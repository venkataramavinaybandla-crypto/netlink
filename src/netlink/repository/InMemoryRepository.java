// Role: Thread-safe in-memory Repository backed by a ConcurrentHashMap.
// Inputs: Identifiable entities and ids.
// Output: Deterministic id-sorted findAll, Optional lookups and delete results.
// Threats: Null/blank ids, mutable entity references escaping, concurrent save/delete races.
// Stack: java.util.ArrayList, java.util.Comparator, java.util.List, java.util.Optional, java.util.concurrent.ConcurrentHashMap, netlink.model.contract.Identifiable
package netlink.repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import netlink.model.contract.Identifiable;

public class InMemoryRepository<T extends Identifiable> implements Repository<T> {

    private final ConcurrentHashMap<String, T> store = new ConcurrentHashMap<>();

    @Override
    public T save(T entity) {
        if (entity == null) {
            throw new IllegalArgumentException("entity must not be null");
        }
        String id = entity.getId();
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("entity id must not be blank");
        }
        store.put(id, entity);
        return entity;
    }

    @Override
    public Optional<T> findById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<T> findAll() {
        List<T> all = new ArrayList<>(store.values());
        all.sort(Comparator.comparing(Identifiable::getId));
        return List.copyOf(all);
    }

    @Override
    public boolean delete(String id) {
        if (id == null) {
            return false;
        }
        return store.remove(id) != null;
    }

    public int size() {
        return store.size();
    }

    /** Drops every entity; used by DataLoader before a reload. */
    public void clear() {
        store.clear();
    }
}
