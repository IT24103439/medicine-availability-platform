package lk.medicineavailability.pharmacy;

import java.time.Instant;
import java.util.UUID;

/** A person's own pharmacy with its review state, which the public pages never show. */
public record MyPharmacyResponse(
        UUID id,
        String name,
        Long localityId,
        String localityName,
        String districtName,
        String address,
        String phone,
        PharmacyStatus status,
        String rejectionReason,
        Instant createdAt) {
}
