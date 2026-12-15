package lk.medicineavailability.catalog;

import java.time.Instant;
import java.util.UUID;

/** A catalogue entry as administrators see it, including entries that are no longer active. */
public record MedicineResponse(
        UUID id, String name, String genericName, String strength, String dosageForm, boolean active, Instant createdAt) {
}
