package lk.medicineavailability.search.repository;

import java.time.Instant;
import java.util.UUID;

/** A listed medicine as stored: the status is not yet checked for freshness. */
public record PharmacyAvailabilityRow(
        UUID medicineId,
        String medicineName,
        String strength,
        String dosageForm,
        String storedStatus,
        Instant lastConfirmedAt) {
}
