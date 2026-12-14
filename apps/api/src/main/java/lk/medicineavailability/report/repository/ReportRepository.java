package lk.medicineavailability.report.repository;

import java.util.UUID;
import lk.medicineavailability.report.domain.Report;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, UUID> {
}
