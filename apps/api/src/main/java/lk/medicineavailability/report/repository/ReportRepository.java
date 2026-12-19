package lk.medicineavailability.report.repository;

import java.util.UUID;
import lk.medicineavailability.report.ReportStatus;
import lk.medicineavailability.report.domain.Report;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    Page<Report> findByStatus(ReportStatus status, Pageable pageable);
}
