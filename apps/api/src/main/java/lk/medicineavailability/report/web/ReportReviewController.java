package lk.medicineavailability.report.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.security.Principal;
import java.util.UUID;
import lk.medicineavailability.platform.PageResponse;
import lk.medicineavailability.report.AdminReportResponse;
import lk.medicineavailability.report.ReportReviewService;
import lk.medicineavailability.report.ReportStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administrator endpoints. The service checks the role; the principal name is the token subject. */
@RestController
@RequestMapping("/api/v1/admin/reports")
class ReportReviewController {

    private final ReportReviewService reviewService;

    ReportReviewController(ReportReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    PageResponse<AdminReportResponse> list(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            Principal principal) {
        return reviewService.list(principal.getName(), status, page, size);
    }

    @PostMapping("/{reportId}/resolve")
    AdminReportResponse resolve(@PathVariable UUID reportId, Principal principal) {
        return reviewService.resolve(principal.getName(), reportId);
    }

    @PostMapping("/{reportId}/dismiss")
    AdminReportResponse dismiss(@PathVariable UUID reportId, Principal principal) {
        return reviewService.dismiss(principal.getName(), reportId);
    }
}
