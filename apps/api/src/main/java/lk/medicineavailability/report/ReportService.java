package lk.medicineavailability.report;

import lk.medicineavailability.catalog.CatalogService;
import lk.medicineavailability.pharmacy.PharmacyService;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.report.domain.Report;
import lk.medicineavailability.report.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final ReportRepository reports;
    private final PharmacyService pharmacyService;
    private final CatalogService catalogService;

    public ReportService(ReportRepository reports, PharmacyService pharmacyService, CatalogService catalogService) {
        this.reports = reports;
        this.pharmacyService = pharmacyService;
        this.catalogService = catalogService;
    }

    /** Stores an open report. It does not change the pharmacy or its availability. */
    @Transactional
    public ReportResponse submit(ReportRequest request) {
        if (!pharmacyService.isApproved(request.pharmacyId())) {
            throw new NotFoundException("PHARMACY_NOT_FOUND", "Pharmacy not found.");
        }
        if (request.medicineId() != null && !catalogService.isActive(request.medicineId())) {
            throw new NotFoundException("MEDICINE_NOT_FOUND", "Medicine not found.");
        }
        Report report = reports.save(new Report(
                request.pharmacyId(), request.medicineId(), request.reportType(), request.description().trim()));
        return new ReportResponse(report.getId());
    }
}
