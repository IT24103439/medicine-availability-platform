package lk.medicineavailability.pharmacy;

/** Registration lifecycle. Only an approved pharmacy appears in search or can update availability. */
public enum PharmacyStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED;

    /** The owner may correct details while the registration waits or after it was rejected, not once it is decided. */
    public boolean ownerMayEdit() {
        return this == PENDING || this == REJECTED;
    }

    /**
     * The decisions an administrator may take. A new registration is approved or rejected, an approved
     * pharmacy can be suspended, and a suspended or rejected one can be approved again.
     */
    public boolean canMoveTo(PharmacyStatus target) {
        return switch (this) {
            case PENDING -> target == APPROVED || target == REJECTED;
            case APPROVED -> target == SUSPENDED;
            case SUSPENDED, REJECTED -> target == APPROVED;
        };
    }
}
