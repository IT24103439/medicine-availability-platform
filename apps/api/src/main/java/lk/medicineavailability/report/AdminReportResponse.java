package lk.medicineavailability.report;

import java.time.Instant;
import java.util.UUID;

/** A report as an administrator reads it. It never says who sent it, because that is not stored. */
public record AdminReportResponse(
        UUID id,
        UUID pharmacyId,
        String pharmacyName,
        UUID medicineId,
        String medicineName,
        String strength,
        String dosageForm,
        ReportType reportType,
        String description,
        ReportStatus status,
        Instant createdAt,
        Instant resolvedAt) {
}
