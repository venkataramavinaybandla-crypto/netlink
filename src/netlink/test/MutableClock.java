// Role: Settable Clock for deterministic booking/cancellation tests.
// Inputs: A starting LocalDateTime, later replaced through set(LocalDateTime).
// Output: instant() and LocalDateTime.now(clock) reflecting the last value set (UTC).
// Threats: Reading a stale value across threads, timezone assumptions drifting from the service, null time.
// Stack: java.time.Clock, java.time.Instant, java.time.LocalDateTime, java.time.ZoneId, java.time.ZoneOffset
package netlink.test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public final class MutableClock extends Clock {

    private volatile LocalDateTime now;

    public MutableClock(LocalDateTime start) {
        this.now = start;
    }

    public void set(LocalDateTime time) {
        if (time == null) {
            throw new IllegalArgumentException("clock time must not be null");
        }
        this.now = time;
    }

    public LocalDateTime localNow() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return now.toInstant(ZoneOffset.UTC);
    }
}
