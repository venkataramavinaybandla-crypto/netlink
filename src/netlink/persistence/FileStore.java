// Role: UTF-8 line file I/O with atomic replace and per-path write serialization.
// Inputs: A Path and the lines to write; a Path to read.
// Output: The file's lines (empty when missing), or an atomically replaced file; PersistenceException on failure.
// Threats: Torn/partial files under concurrent writers, stale temp files, directories posing as files, lock leaks.
// Stack: java.io.IOException, java.nio.charset.StandardCharsets, java.nio.file.AtomicMoveNotSupportedException, java.nio.file.Files, java.nio.file.Path, java.nio.file.StandardCopyOption, java.time.Duration, java.time.Instant, java.util.List, java.util.UUID, java.util.concurrent.ConcurrentHashMap, netlink.exception.PersistenceException
package netlink.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import netlink.exception.PersistenceException;

public final class FileStore {

    private static final Duration STALE_TEMP_AGE = Duration.ofMinutes(5);
    private static final ConcurrentHashMap<String, Object> LOCKS = new ConcurrentHashMap<>();

    private FileStore() {
    }

    public static List<String> readLines(Path path) throws PersistenceException {
        if (path == null) {
            throw new PersistenceException("data path must not be null");
        }
        Path absolute = path.toAbsolutePath();
        deleteStaleTempFiles(absolute.getParent());
        try {
            if (!Files.exists(absolute)) {
                return List.of();
            }
            if (!Files.isRegularFile(absolute)) {
                throw new PersistenceException("data path is not a regular file: " + absolute);
            }
            return List.copyOf(Files.readAllLines(absolute, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new PersistenceException("cannot read " + absolute, failure);
        }
    }

    public static void writeAtomic(Path path, List<String> lines) throws PersistenceException {
        if (path == null || lines == null) {
            throw new PersistenceException("a write needs a path and lines");
        }
        Path absolute = path.toAbsolutePath();
        Object lock = LOCKS.computeIfAbsent(absolute.toString(), key -> new Object());
        synchronized (lock) {
            Path temp = null;
            try {
                Path parent = absolute.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                temp = absolute.resolveSibling(
                        absolute.getFileName() + "." + UUID.randomUUID() + ".tmp");
                Files.write(temp, lines, StandardCharsets.UTF_8);
                try {
                    Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
                }
                temp = null;
            } catch (IOException failure) {
                PersistenceException wrapped = new PersistenceException("cannot write " + absolute, failure);
                if (temp != null) {
                    try {
                        Files.deleteIfExists(temp);
                    } catch (IOException cleanup) {
                        wrapped.addSuppressed(cleanup);
                    }
                }
                throw wrapped;
            }
        }
    }

    private static void deleteStaleTempFiles(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        try (var entries = Files.list(directory)) {
            entries.filter(entry -> entry.getFileName().toString().endsWith(".tmp"))
                    .filter(entry -> {
                        try {
                            return Files.getLastModifiedTime(entry).toInstant()
                                    .isBefore(Instant.now().minus(STALE_TEMP_AGE));
                        } catch (IOException failure) {
                            return false;
                        }
                    })
                    .forEach(entry -> {
                        try {
                            Files.deleteIfExists(entry);
                        } catch (IOException ignored) {
                            // A temp file that cannot be removed now is retried on the next load.
                        }
                    });
        } catch (IOException ignored) {
            // Listing a directory we cannot read is reported later by the actual file read.
        }
    }
}
