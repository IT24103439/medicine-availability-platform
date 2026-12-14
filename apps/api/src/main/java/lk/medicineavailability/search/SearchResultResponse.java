package lk.medicineavailability.search;

import java.time.Instant;
import java.util.UUID;
import lk.medicineavailability.availability.PublicAvailabilityStatus;

/** One pharmacy that lists a medicine, with the status the public may see. No quantities. */
public record SearchResultResponse(
        UUID pharmacyId,
        String pharmacyName,
        String address,
        String localityName,
        String districtName,
        UUID medicineId,
        String medicineName,
        String strength,
        String dosageForm,
        PublicAvailabilityStatus status,
        Instant lastConfirmedAt) {
}
