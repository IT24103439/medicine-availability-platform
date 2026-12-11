package lk.medicineavailability.pharmacy.domain;

/** Registration lifecycle. Only an approved pharmacy appears in search or can update availability. */
public enum PharmacyStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED
}
