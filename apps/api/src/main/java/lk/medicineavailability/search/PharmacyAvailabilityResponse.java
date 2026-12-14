package lk.medicineavailability.search;

import java.time.Instant;
import java.util.UUID;
import lk.medicineavailability.availability.PublicAvailabilityStatus;

/** One medicine a pharmacy lists, with the status the public may see. No quantities. */
public record PharmacyAvailabilityResponse(
        UUID medicineId,
        String medicineName,
        String strength,
        String dosageForm,
        PublicAvailabilityStatus status,
        Instant lastConfirmedAt) {
}
