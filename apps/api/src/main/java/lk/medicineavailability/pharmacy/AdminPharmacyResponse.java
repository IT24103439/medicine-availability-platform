package lk.medicineavailability.pharmacy;

import java.time.Instant;
import java.util.UUID;

/** A pharmacy as an administrator reviews it. Nothing identifies the person who registered it. */
public record AdminPharmacyResponse(
        UUID id,
        String name,
        Long localityId,
        String localityName,
        String districtName,
        String address,
        String phone,
        PharmacyStatus status,
        String rejectionReason,
        Instant createdAt,
        Instant reviewedAt) {
}
