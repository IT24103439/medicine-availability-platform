package lk.medicineavailability.search.repository;

import java.time.Instant;
import java.util.UUID;

/** A result row as stored: the status is not yet checked for freshness. */
public record SearchRow(
        UUID pharmacyId,
        String pharmacyName,
        String address,
        String localityName,
        String districtName,
        UUID medicineId,
        String medicineName,
        String strength,
        String dosageForm,
        String storedStatus,
        Instant lastConfirmedAt) {
}
