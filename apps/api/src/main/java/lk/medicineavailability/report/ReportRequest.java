package lk.medicineavailability.report;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * A report from a visitor. {@code medicineId} is optional because a report can be about the
 * pharmacy as a whole. The description needs 10 to 1000 characters once surrounding spaces are removed.
 */
public record ReportRequest(
        @NotNull UUID pharmacyId,
        UUID medicineId,
        @NotNull ReportType reportType,
        @Size(max = 1000)
                @Pattern(regexp = "(?s)\\s*\\S.{8,}\\S\\s*", message = "must contain at least 10 characters")
                String description) {
}
