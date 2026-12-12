package lk.medicineavailability.availability;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AvailabilityFreshnessTest {

    private static final Duration THRESHOLD = Duration.ofHours(72);
    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    @Test
    void showsAvailableWhenConfirmedRecently() {
        PublicAvailabilityStatus status =
                AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, NOW.minus(Duration.ofHours(1)), NOW, THRESHOLD);

        assertThat(status).isEqualTo(PublicAvailabilityStatus.AVAILABLE);
    }

    @Test
    void showsUnavailableWhenConfirmedRecently() {
        PublicAvailabilityStatus status =
                AvailabilityFreshness.resolve(AvailabilityStatus.UNAVAILABLE, NOW.minus(Duration.ofHours(1)), NOW, THRESHOLD);

        assertThat(status).isEqualTo(PublicAvailabilityStatus.UNAVAILABLE);
    }

    @Test
    void keepsTheStoredStatusJustInsideTheThreshold() {
        Instant confirmed = NOW.minus(THRESHOLD).plusSeconds(1);

        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, confirmed, NOW, THRESHOLD))
                .isEqualTo(PublicAvailabilityStatus.AVAILABLE);
        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.UNAVAILABLE, confirmed, NOW, THRESHOLD))
                .isEqualTo(PublicAvailabilityStatus.UNAVAILABLE);
    }

    @Test
    void keepsTheStoredStatusExactlyAtTheThreshold() {
        Instant confirmed = NOW.minus(THRESHOLD);

        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, confirmed, NOW, THRESHOLD))
                .isEqualTo(PublicAvailabilityStatus.AVAILABLE);
    }

    @Test
    void showsUnknownJustPastTheThreshold() {
        Instant confirmed = NOW.minus(THRESHOLD).minusSeconds(1);

        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, confirmed, NOW, THRESHOLD))
                .isEqualTo(PublicAvailabilityStatus.UNKNOWN);
    }

    @Test
    void neverShowsOutdatedInformationAsUnavailable() {
        Instant confirmed = NOW.minus(Duration.ofDays(30));

        PublicAvailabilityStatus status =
                AvailabilityFreshness.resolve(AvailabilityStatus.UNAVAILABLE, confirmed, NOW, THRESHOLD);

        assertThat(status).isEqualTo(PublicAvailabilityStatus.UNKNOWN);
    }

    @Test
    void showsUnknownWhenThereIsNoRecord() {
        assertThat(AvailabilityFreshness.resolve(null, null, NOW, THRESHOLD))
                .isEqualTo(PublicAvailabilityStatus.UNKNOWN);
    }

    @Test
    void followsAChangedThreshold() {
        Instant confirmed = NOW.minus(Duration.ofHours(30));

        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, confirmed, NOW, Duration.ofHours(24)))
                .isEqualTo(PublicAvailabilityStatus.UNKNOWN);
        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, confirmed, NOW, Duration.ofHours(48)))
                .isEqualTo(PublicAvailabilityStatus.AVAILABLE);
    }

    @Test
    void treatsAConfirmationSlightlyInTheFutureAsFresh() {
        Instant confirmed = NOW.plusSeconds(5);

        assertThat(AvailabilityFreshness.resolve(AvailabilityStatus.AVAILABLE, confirmed, NOW, THRESHOLD))
                .isEqualTo(PublicAvailabilityStatus.AVAILABLE);
    }
}
