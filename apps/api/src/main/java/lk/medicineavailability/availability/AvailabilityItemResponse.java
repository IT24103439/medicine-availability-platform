package lk.medicineavailability.availability;

import java.time.Instant;
import java.util.UUID;

/**
 * One medicine a pharmacy lists, as its own staff see it. {@code status} is what was last stated;
 * {@code publicStatus} is what the public sees, which is {@code UNKNOWN} once the confirmation is outdated.
 */
public record AvailabilityItemResponse(
        UUID medicineId,
        String medicineName,
        String genericName,
        String strength,
        String dosageForm,
        boolean medicineActive,
        AvailabilityStatus status,
        PublicAvailabilityStatus publicStatus,
        Instant lastConfirmedAt) {
}
