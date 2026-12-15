package lk.medicineavailability.pharmacy.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lk.medicineavailability.pharmacy.PharmacyStatus;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A pharmacy and its registration state. The locality and the users are referenced by id only,
 * because they belong to the location and identity modules.
 */
@Entity
@Table(name = "pharmacy")
public class Pharmacy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "locality_id", nullable = false)
    private Long localityId;

    @Column(name = "address", nullable = false, length = 255)
    private String address;

    @Column(name = "phone", length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PharmacyStatus status = PharmacyStatus.PENDING;

    @Column(name = "registered_by", nullable = false, updatable = false)
    private Long registeredBy;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Guards against two administrators or a staff member and an administrator editing at once.
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Pharmacy() {
        // Required by JPA.
    }

    public Pharmacy(String name, Long localityId, String address, String phone, Long registeredBy) {
        this.name = name;
        this.localityId = localityId;
        this.address = address;
        this.phone = phone;
        this.registeredBy = registeredBy;
    }

    /**
     * Records an administrator's decision. A rejection reason exists only while the pharmacy is
     * rejected, which the database also enforces.
     */
    public void review(PharmacyStatus decision, Long reviewer, Instant at, String reason) {
        this.status = decision;
        this.reviewedBy = reviewer;
        this.reviewedAt = at;
        this.rejectionReason = decision == PharmacyStatus.REJECTED ? reason : null;
    }

    /** The owner's corrected details. The registration goes back to PENDING and any earlier decision is cleared. */
    public void resubmit(String name, Long localityId, String address, String phone) {
        this.name = name;
        this.localityId = localityId;
        this.address = address;
        this.phone = phone;
        this.status = PharmacyStatus.PENDING;
        this.reviewedBy = null;
        this.reviewedAt = null;
        this.rejectionReason = null;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Long getLocalityId() {
        return localityId;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public PharmacyStatus getStatus() {
        return status;
    }

    public Long getRegisteredBy() {
        return registeredBy;
    }

    public Long getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
