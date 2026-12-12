package lk.medicineavailability.availability.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/** Identifies one medicine at one pharmacy. */
@Embeddable
public record AvailabilityId(
        @Column(name = "pharmacy_id", nullable = false) UUID pharmacyId,
        @Column(name = "medicine_id", nullable = false) UUID medicineId) {
}
