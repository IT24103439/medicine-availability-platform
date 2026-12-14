package lk.medicineavailability.identity;

/** Application roles, stored in the database rather than read from token claims (ADR 0005). */
public enum Role {
    ADMIN,
    PHARMACY_STAFF
}
