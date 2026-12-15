package lk.medicineavailability.pharmacy;

import java.util.UUID;

/** The approved pharmacy a signed-in staff member manages, and that member's local user id. */
public record ManagedPharmacy(UUID pharmacyId, Long userId) {
}
