package lk.medicineavailability.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.PublicTestData;
import lk.medicineavailability.report.domain.Report;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class ReportSchemaIntegrationTest {

    private static final String VALID_DESCRIPTION = "The shop said it had no stock today.";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private UUID pharmacyId;
    private UUID medicineId;
    private Long userId;

    @BeforeEach
    void seed() {
        PublicTestData data = new PublicTestData(jdbc, Instant.now());
        Long locality = data.locality("Kandy", "Peradeniya");
        pharmacyId = data.pharmacy("Hillside Chemists", locality, "APPROVED");
        medicineId = data.medicine("Paracetamol", null, "500 mg", "tablet", true);
        userId = jdbc.queryForObject("select id from app_user where subject = 'staff-subject'", Long.class);
    }

    @Test
    void savesAnOpenReportAndReloadsIt() {
        Report report = new Report(pharmacyId, medicineId, ReportType.INCORRECT_AVAILABILITY, VALID_DESCRIPTION);
        entityManager.persist(report);
        entityManager.flush();
        entityManager.clear();

        Report loaded = entityManager.find(Report.class, report.getId());

        assertThat(loaded.getPharmacyId()).isEqualTo(pharmacyId);
        assertThat(loaded.getMedicineId()).isEqualTo(medicineId);
        assertThat(loaded.getReportType()).isEqualTo(ReportType.INCORRECT_AVAILABILITY);
        assertThat(loaded.getDescription()).isEqualTo(VALID_DESCRIPTION);
        assertThat(loaded.getStatus()).isEqualTo(ReportStatus.OPEN);
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    @Test
    void allowsAReportWithoutAMedicine() {
        Report report = new Report(pharmacyId, null, ReportType.INCORRECT_PHARMACY_INFORMATION, VALID_DESCRIPTION);
        entityManager.persist(report);
        entityManager.flush();

        assertThat(report.getId()).isNotNull();
    }

    @Test
    void storesNoInformationAboutWhoReported() {
        List<String> columns = jdbc.queryForList(
                "select column_name from information_schema.columns where table_name = 'report'", String.class);

        assertThat(columns).containsExactlyInAnyOrder(
                "id", "pharmacy_id", "medicine_id", "report_type", "description", "status", "created_at",
                "resolved_by", "resolved_at");
    }

    @Test
    void rejectsAnUnknownType() {
        assertThatThrownBy(() -> insert("OTHER", VALID_DESCRIPTION, "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_type_ck");
    }

    @Test
    void rejectsAnUnknownStatus() {
        // Resolution details are filled in so that only the status check can fail.
        assertThatThrownBy(() -> jdbc.update(
                        "insert into report (pharmacy_id, report_type, description, status, resolved_by, resolved_at)"
                                + " values (?, 'INCORRECT_AVAILABILITY', ?, 'DELETED', ?, now())",
                        pharmacyId, VALID_DESCRIPTION, userId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_status_ck");
    }

    @Test
    void rejectsADescriptionThatIsTooShortOrBlank() {
        assertThatThrownBy(() -> insert("INCORRECT_AVAILABILITY", "too short", "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_description_length_ck");
    }

    @Test
    void rejectsADescriptionThatIsOnlySpaces() {
        assertThatThrownBy(() -> insert("INCORRECT_AVAILABILITY", " ".repeat(30), "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_description_length_ck");
    }

    @Test
    void rejectsADescriptionThatIsTooLong() {
        assertThatThrownBy(() -> insert("INCORRECT_AVAILABILITY", "x".repeat(1001), "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("too long");
    }

    @Test
    void rejectsAnUnknownPharmacy() {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into report (pharmacy_id, report_type, description) values (?, 'INCORRECT_AVAILABILITY', ?)",
                        UUID.randomUUID(), VALID_DESCRIPTION))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_pharmacy_fk");
    }

    @Test
    void rejectsAnUnknownMedicine() {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into report (pharmacy_id, medicine_id, report_type, description)"
                                + " values (?, ?, 'INCORRECT_AVAILABILITY', ?)",
                        pharmacyId, UUID.randomUUID(), VALID_DESCRIPTION))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_medicine_fk");
    }

    @Test
    void requiresAResolutionTimeForAReportThatIsNotOpen() {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into report (pharmacy_id, report_type, description, status, resolved_by, resolved_at)"
                                + " values (?, 'INCORRECT_AVAILABILITY', ?, 'RESOLVED', null, null)",
                        pharmacyId, VALID_DESCRIPTION))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_resolution_status_ck");
    }

    @Test
    void keepsAnOpenReportFreeOfResolutionDetails() {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into report (pharmacy_id, report_type, description, status, resolved_by, resolved_at)"
                                + " values (?, 'INCORRECT_AVAILABILITY', ?, 'OPEN', ?, now())",
                        pharmacyId, VALID_DESCRIPTION, userId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_resolution_status_ck");
    }

    @Test
    void recordsAResolutionWithItsReviewerAndTime() {
        int rows = jdbc.update(
                "insert into report (pharmacy_id, report_type, description, status, resolved_by, resolved_at)"
                        + " values (?, 'INCORRECT_AVAILABILITY', ?, 'RESOLVED', ?, now())",
                pharmacyId, VALID_DESCRIPTION, userId);

        assertThat(rows).isEqualTo(1);
    }

    @Test
    void requiresAReviewerAndATimeTogether() {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into report (pharmacy_id, report_type, description, status, resolved_by, resolved_at)"
                                + " values (?, 'INCORRECT_AVAILABILITY', ?, 'DISMISSED', null, now())",
                        pharmacyId, VALID_DESCRIPTION))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("report_resolution_complete_ck");
    }

    private void insert(String type, String description, String status) {
        jdbc.update(
                "insert into report (pharmacy_id, report_type, description, status) values (?, ?, ?, ?)",
                pharmacyId, type, description, status);
    }
}
