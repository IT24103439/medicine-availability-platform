package lk.medicineavailability.report;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lk.medicineavailability.catalog.CatalogService;
import lk.medicineavailability.catalog.MedicineResponse;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.identity.UserAccount;
import lk.medicineavailability.pharmacy.PharmacyService;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.platform.PageResponse;
import lk.medicineavailability.report.domain.Report;
import lk.medicineavailability.report.repository.ReportRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators read reports and close them as resolved or dismissed. Closing a report records the
 * decision only; any correction is made separately through the module that owns the data.
 */
@Service
public class ReportReviewService {

    // Oldest first, so reports are handled in the order they arrived.
    private static final Sort REVIEW_ORDER = Sort.by("createdAt", "id");

    private final ReportRepository reports;
    private final IdentityService identityService;
    private final PharmacyService pharmacyService;
    private final CatalogService catalogService;
    private final Clock clock;

    public ReportReviewService(
            ReportRepository reports,
            IdentityService identityService,
            PharmacyService pharmacyService,
            CatalogService catalogService,
            Clock clock) {
        this.reports = reports;
        this.identityService = identityService;
        this.pharmacyService = pharmacyService;
        this.catalogService = catalogService;
        this.clock = clock;
    }

    /** {@code status} null lists reports in every state. */
    @Transactional(readOnly = true)
    public PageResponse<AdminReportResponse> list(String subject, ReportStatus status, int page, int size) {
        requireAdmin(subject);
        PageRequest paging = PageRequest.of(page, size, REVIEW_ORDER);
        Page<Report> result = status == null ? reports.findAll(paging) : reports.findByStatus(status, paging);
        List<AdminReportResponse> content = toResponses(result.getContent());
        return PageResponse.of(content, page, size, result.getTotalElements());
    }

    @Transactional
    public AdminReportResponse resolve(String subject, UUID reportId) {
        return close(subject, reportId, ReportStatus.RESOLVED);
    }

    @Transactional
    public AdminReportResponse dismiss(String subject, UUID reportId) {
        return close(subject, reportId, ReportStatus.DISMISSED);
    }

    private AdminReportResponse close(String subject, UUID reportId, ReportStatus outcome) {
        UserAccount admin = requireAdmin(subject);
        Report report = reports.findById(reportId)
                .orElseThrow(() -> new NotFoundException("REPORT_NOT_FOUND", "Report not found."));
        if (report.getStatus() != ReportStatus.OPEN) {
            throw new ConflictException("REPORT_ALREADY_CLOSED", "This report has already been closed.");
        }
        report.close(outcome, admin.id(), clock.instant());
        return toResponses(List.of(reports.saveAndFlush(report))).get(0);
    }

    private List<AdminReportResponse> toResponses(List<Report> found) {
        Map<UUID, String> pharmacyNames =
                pharmacyService.findNames(found.stream().map(Report::getPharmacyId).collect(Collectors.toSet()));
        Set<UUID> medicineIds =
                found.stream().map(Report::getMedicineId).filter(id -> id != null).collect(Collectors.toSet());
        Map<UUID, MedicineResponse> medicines = catalogService.findMedicines(medicineIds).stream()
                .collect(Collectors.toMap(MedicineResponse::id, Function.identity()));
        return found.stream().map(report -> toResponse(report, pharmacyNames, medicines)).toList();
    }

    private static AdminReportResponse toResponse(
            Report report, Map<UUID, String> pharmacyNames, Map<UUID, MedicineResponse> medicines) {
        MedicineResponse medicine = report.getMedicineId() == null ? null : medicines.get(report.getMedicineId());
        return new AdminReportResponse(
                report.getId(),
                report.getPharmacyId(),
                pharmacyNames.get(report.getPharmacyId()),
                report.getMedicineId(),
                medicine == null ? null : medicine.name(),
                medicine == null ? null : medicine.strength(),
                medicine == null ? null : medicine.dosageForm(),
                report.getReportType(),
                report.getDescription(),
                report.getStatus(),
                report.getCreatedAt(),
                report.getResolvedAt());
    }

    private UserAccount requireAdmin(String subject) {
        return identityService.findBySubject(subject)
                .filter(user -> user.role() == Role.ADMIN)
                .orElseThrow(() -> new ForbiddenException("FORBIDDEN", "Only administrators can do this."));
    }
}
