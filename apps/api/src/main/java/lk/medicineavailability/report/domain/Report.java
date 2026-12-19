package lk.medicineavailability.report.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lk.medicineavailability.report.ReportStatus;
import lk.medicineavailability.report.ReportType;
import org.hibernate.annotations.CreationTimestamp;

/**
 * A user report about incorrect information. It records what was reported and never who reported
 * it. The pharmacy, medicine and reviewer belong to other modules and are referenced by id only.
 */
@Entity
@Table(name = "report")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "pharmacy_id", nullable = false, updatable = false)
    private UUID pharmacyId;

    @Column(name = "medicine_id", updatable = false)
    private UUID medicineId;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_type", nullable = false, updatable = false, length = 40)
    private ReportType reportType;

    @Column(name = "description", nullable = false, updatable = false, length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReportStatus status = ReportStatus.OPEN;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected Report() {
        // Required by JPA.
    }

    public Report(UUID pharmacyId, UUID medicineId, ReportType reportType, String description) {
        this.pharmacyId = pharmacyId;
        this.medicineId = medicineId;
        this.reportType = reportType;
        this.description = description;
    }

    /** Closes the report. Only the report itself changes; nothing it is about is touched. */
    public void close(ReportStatus outcome, Long reviewer, Instant at) {
        this.status = outcome;
        this.resolvedBy = reviewer;
        this.resolvedAt = at;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPharmacyId() {
        return pharmacyId;
    }

    public UUID getMedicineId() {
        return medicineId;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public String getDescription() {
        return description;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getResolvedBy() {
        return resolvedBy;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
