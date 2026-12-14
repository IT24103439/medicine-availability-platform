package lk.medicineavailability.platform.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Counts requests per key in fixed time windows, in memory. Counts are lost on restart and are not
 * shared between instances, which is acceptable for a single instance (ADR 0006).
 */
class RateLimiter {

    /** The answer for one request. {@code retryAfterSeconds} is at least 1 when the request is rejected. */
    record Decision(boolean allowed, long retryAfterSeconds) {
    }

    private record Window(Instant start, int count) {
    }

    private final Clock clock;
    private final Duration windowLength;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> lastPurge;

    RateLimiter(Clock clock, Duration windowLength) {
        this.clock = clock;
        this.windowLength = windowLength;
        this.lastPurge = new AtomicReference<>(clock.instant());
    }

    Decision tryAcquire(String key, int limit) {
        Instant now = clock.instant();
        purgeExpired(now);
        // compute() runs atomically per key, so concurrent requests cannot exceed the limit together.
        Window window = windows.compute(key, (ignored, current) -> isOver(current, now)
                ? new Window(now, 1)
                : new Window(current.start(), current.count() + 1));
        if (window.count() <= limit) {
            return new Decision(true, 0);
        }
        long remainingMillis = Duration.between(now, window.start().plus(windowLength)).toMillis();
        return new Decision(false, Math.max(1, (remainingMillis + 999) / 1000));
    }

    int trackedClients() {
        return windows.size();
    }

    // At most once per window, drop the clients that have not made a request since their window ended,
    // so the map only holds clients seen in the last minute or so.
    private void purgeExpired(Instant now) {
        Instant previous = lastPurge.get();
        if (now.isBefore(previous.plus(windowLength)) || !lastPurge.compareAndSet(previous, now)) {
            return;
        }
        windows.entrySet().removeIf(entry -> isOver(entry.getValue(), now));
    }

    private boolean isOver(Window window, Instant now) {
        return window == null || !now.isBefore(window.start().plus(windowLength));
    }
}
