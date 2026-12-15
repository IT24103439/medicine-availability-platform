package lk.medicineavailability.availability.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lk.medicineavailability.availability.AvailabilityStatus;

/**
 * What a pharmacy last confirmed about one medicine. The pharmacy, medicine and user are referenced
 * by id only, because they belong to other modules.
 */
@Entity
@Table(name = "availability")
public class Availability {

    @EmbeddedId
    private AvailabilityId id;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AvailabilityStatus status;

    @Column(name = "last_confirmed_at", nullable = false)
    private Instant lastConfirmedAt;

    @Column(name = "updated_by", nullable = false)
    private Long updatedBy;

    protected Availability() {
        // Required by JPA.
    }

    public Availability(AvailabilityId id, AvailabilityStatus status, Instant lastConfirmedAt, Long updatedBy) {
        this.id = id;
        this.status = status;
        this.lastConfirmedAt = lastConfirmedAt;
        this.updatedBy = updatedBy;
    }

    /** Records a confirmation: the status the pharmacy states now, as of {@code at}. */
    public void confirm(AvailabilityStatus status, Instant at, Long userId) {
        this.status = status;
        this.lastConfirmedAt = at;
        this.updatedBy = userId;
    }

    public AvailabilityId getId() {
        return id;
    }

    public AvailabilityStatus getStatus() {
        return status;
    }

    public Instant getLastConfirmedAt() {
        return lastConfirmedAt;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }
}
