package lk.medicineavailability.availability;

import java.time.Duration;
import java.time.Instant;

/**
 * The freshness rule from ADR 0008. Information that is missing or older than the threshold is
 * {@code UNKNOWN}, never {@code UNAVAILABLE}, because stale information says nothing about stock.
 */
public final class AvailabilityFreshness {

    private AvailabilityFreshness() {
    }

    /**
     * Resolves the public status.
     *
     * @param stored the stored status, or {@code null} when the pharmacy has no record for the medicine
     * @param lastConfirmedAt when the status was last confirmed, or {@code null} when there is no record
     * @param now the current time
     * @param threshold how long a confirmation stays valid; a confirmation exactly this old is still valid
     */
    public static PublicAvailabilityStatus resolve(
            AvailabilityStatus stored, Instant lastConfirmedAt, Instant now, Duration threshold) {
        if (stored == null || lastConfirmedAt == null || isOutdated(lastConfirmedAt, now, threshold)) {
            return PublicAvailabilityStatus.UNKNOWN;
        }
        return switch (stored) {
            case AVAILABLE -> PublicAvailabilityStatus.AVAILABLE;
            case UNAVAILABLE -> PublicAvailabilityStatus.UNAVAILABLE;
        };
    }

    // A confirmation time slightly ahead of this server's clock is treated as fresh, not as an error.
    private static boolean isOutdated(Instant lastConfirmedAt, Instant now, Duration threshold) {
        return Duration.between(lastConfirmedAt, now).compareTo(threshold) > 0;
    }
}
