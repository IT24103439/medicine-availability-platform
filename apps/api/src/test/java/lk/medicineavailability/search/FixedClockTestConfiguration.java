package lk.medicineavailability.search;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the system clock so freshness can be tested at exact times. */
@TestConfiguration
class FixedClockTestConfiguration {

    static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    @Bean
    @Primary
    Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }
}
