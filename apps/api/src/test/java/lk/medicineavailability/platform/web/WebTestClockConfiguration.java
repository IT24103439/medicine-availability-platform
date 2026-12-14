package lk.medicineavailability.platform.web;

import java.time.Clock;
import java.time.Instant;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Web slice tests load the rate limit filter, which needs a clock. */
@TestConfiguration
class WebTestClockConfiguration {

    @Bean
    Clock clock() {
        return new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    }
}
