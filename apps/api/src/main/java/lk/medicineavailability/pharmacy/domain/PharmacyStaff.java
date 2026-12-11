package lk.medicineavailability.pharmacy.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Links a user to the one pharmacy they manage. The user id is the key, so a user has one pharmacy. */
@Entity
@Table(name = "pharmacy_staff")
public class PharmacyStaff {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pharmacy_id", nullable = false, updatable = false)
    private Pharmacy pharmacy;

    protected PharmacyStaff() {
        // Required by JPA.
    }

    public PharmacyStaff(Long userId, Pharmacy pharmacy) {
        this.userId = userId;
        this.pharmacy = pharmacy;
    }

    public Long getUserId() {
        return userId;
    }

    public Pharmacy getPharmacy() {
        return pharmacy;
    }
}
