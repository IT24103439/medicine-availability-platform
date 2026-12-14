package lk.medicineavailability.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Instant START = Instant.parse("2026-12-12T10:00:00Z");

    private final MutableClock clock = new MutableClock(START);
    private final RateLimiter limiter = new RateLimiter(clock, WINDOW);

    @Test
    void allowsRequestsUpToTheLimit() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("client", 3).allowed()).isTrue();
        }
    }

    @Test
    void rejectsTheRequestAfterTheLimit() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("client", 3);
        }

        assertThat(limiter.tryAcquire("client", 3).allowed()).isFalse();
        assertThat(limiter.tryAcquire("client", 3).allowed()).isFalse();
    }

    @Test
    void countsEachKeyOnItsOwn() {
        limiter.tryAcquire("first", 1);

        assertThat(limiter.tryAcquire("first", 1).allowed()).isFalse();
        assertThat(limiter.tryAcquire("second", 1).allowed()).isTrue();
    }

    @Test
    void tellsHowLongToWaitUntilTheWindowEnds() {
        limiter.tryAcquire("client", 1);
        clock.advance(Duration.ofSeconds(20));

        RateLimiter.Decision decision = limiter.tryAcquire("client", 1);

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.retryAfterSeconds()).isEqualTo(40);
    }

    @Test
    void roundsTheWaitUpToAtLeastOneSecond() {
        limiter.tryAcquire("client", 1);
        clock.advance(Duration.ofMillis(59_900));

        assertThat(limiter.tryAcquire("client", 1).retryAfterSeconds()).isEqualTo(1);
    }

    @Test
    void startsANewWindowWhenTheOldOneEnds() {
        limiter.tryAcquire("client", 1);
        assertThat(limiter.tryAcquire("client", 1).allowed()).isFalse();

        clock.advance(WINDOW);

        assertThat(limiter.tryAcquire("client", 1).allowed()).isTrue();
    }

    @Test
    void rejectedRequestsDoNotExtendTheWindow() {
        limiter.tryAcquire("client", 1);
        clock.advance(Duration.ofSeconds(30));
        limiter.tryAcquire("client", 1);
        clock.advance(Duration.ofSeconds(30));

        assertThat(limiter.tryAcquire("client", 1).allowed()).isTrue();
    }

    @Test
    void forgetsClientsWhoseWindowHasEnded() {
        limiter.tryAcquire("a", 5);
        limiter.tryAcquire("b", 5);
        assertThat(limiter.trackedClients()).isEqualTo(2);

        clock.advance(WINDOW.plusSeconds(1));
        limiter.tryAcquire("c", 5);

        assertThat(limiter.trackedClients()).isEqualTo(1);
    }

    @Test
    void neverAllowsMoreThanTheLimitUnderConcurrentRequests() throws Exception {
        int limit = 50;
        var allowed = new java.util.concurrent.atomic.AtomicInteger();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var tasks = new java.util.ArrayList<java.util.concurrent.Callable<Void>>();
        for (int i = 0; i < 400; i++) {
            tasks.add(() -> {
                if (limiter.tryAcquire("client", limit).allowed()) {
                    allowed.incrementAndGet();
                }
                return null;
            });
        }
        pool.invokeAll(tasks);
        pool.shutdown();

        assertThat(allowed.get()).isEqualTo(limit);
    }
}
