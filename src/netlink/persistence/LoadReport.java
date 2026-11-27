// Role: Immutable result of a data load: rows accepted per file plus warnings for skipped rows.
// Inputs: A map of file name to loaded row count and a list of warning strings.
// Output: Counts per file and warnings formatted as "file:line reason".
// Threats: Mutable maps/lists leaking, warnings losing their line numbers, counts hiding partial loads.
// Stack: java.util.List, java.util.Map
package netlink.persistence;

import java.util.List;
import java.util.Map;

public record LoadReport(Map<String, Integer> counts, List<String> warnings) {

    public LoadReport {
        if (counts == null || warnings == null) {
            throw new IllegalArgumentException("a load report needs counts and warnings");
        }
        counts = Map.copyOf(counts);
        warnings = List.copyOf(warnings);
    }

    public int count(String file) {
        return counts.getOrDefault(file, 0);
    }

    public int totalRows() {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    public boolean isClean() {
        return warnings.isEmpty();
    }
}
