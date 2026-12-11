package lk.medicineavailability.pharmacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.pharmacy.domain.Pharmacy;
import lk.medicineavailability.pharmacy.domain.PharmacyStaff;
import lk.medicineavailability.pharmacy.domain.PharmacyStatus;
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
class PharmacySchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Long localityId;
    private Long staffUserId;
    private Long adminUserId;

    @BeforeEach
    void createReferencedRows() {
        localityId = jdbcTemplate.queryForObject(
                "insert into locality (district_id, name) select id, 'Peradeniya' from district where name = 'Kandy'"
                        + " returning id",
                Long.class);
        staffUserId = insertUser("staff-subject", "PHARMACY_STAFF");
        adminUserId = insertUser("admin-subject", "ADMIN");
    }

    @Test
    void savesANewPharmacyAsPendingWithVersionAndTimestamps() {
        Pharmacy saved = new Pharmacy("Hillside Chemists", localityId, "72 Peradeniya Road", "081 222 0102", staffUserId);
        entityManager.persist(saved);
        entityManager.flush();
        entityManager.clear();

        Pharmacy loaded = entityManager.find(Pharmacy.class, saved.getId());

        assertThat(loaded.getId()).isNotNull();
        assertThat(loaded.getStatus()).isEqualTo(PharmacyStatus.PENDING);
        assertThat(loaded.getLocalityId()).isEqualTo(localityId);
        assertThat(loaded.getRegisteredBy()).isEqualTo(staffUserId);
        assertThat(loaded.getVersion()).isZero();
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
    }

    @Test
    void linksAStaffMemberToTheirPharmacy() {
        Pharmacy pharmacy = new Pharmacy("Lakeview Pharmacy", localityId, "14 Dalada Veediya", null, staffUserId);
        entityManager.persist(pharmacy);
        entityManager.persist(new PharmacyStaff(staffUserId, pharmacy));
        entityManager.flush();
        entityManager.clear();

        PharmacyStaff loaded = entityManager.find(PharmacyStaff.class, staffUserId);

        assertThat(loaded.getPharmacy().getName()).isEqualTo("Lakeview Pharmacy");
    }

    @Test
    void allowsAUserToBelongToOnlyOnePharmacy() {
        UUID first = insertPharmacy("First Pharmacy", "PENDING");
        UUID second = insertPharmacy("Second Pharmacy", "PENDING");
        insertStaff(staffUserId, first);

        assertThatThrownBy(() -> insertStaff(staffUserId, second))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pharmacy_staff_pk");
    }

    @Test
    void rejectsAPharmacyInAnUnknownLocality() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "insert into pharmacy (name, locality_id, address, registered_by) values (?, ?, ?, ?)",
                        "Nowhere Pharmacy", 999_999L, "1 Main Street", staffUserId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pharmacy_locality_fk");
    }

    @Test
    void rejectsAnUnknownStatus() {
        // Reviewed, so the status check is the only rule this row breaks.
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "insert into pharmacy (name, locality_id, address, registered_by, status, reviewed_by, reviewed_at)"
                                + " values (?, ?, ?, ?, 'CLOSED', ?, now())",
                        "Closed Pharmacy", localityId, "1 Main Street", staffUserId, adminUserId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pharmacy_status_ck");
    }

    @Test
    void rejectsAnInvalidPhoneNumber() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "insert into pharmacy (name, locality_id, address, phone, registered_by) values (?, ?, ?, ?, ?)",
                        "Phone Pharmacy", localityId, "1 Main Street", "call me", staffUserId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pharmacy_phone_format_ck");
    }

    @Test
    void requiresAReviewForAnApprovedPharmacy() {
        assertThatThrownBy(() -> insertPharmacy("Unreviewed Pharmacy", "APPROVED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pharmacy_review_required_ck");
    }

    @Test
    void requiresAReasonForARejectedPharmacy() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "insert into pharmacy (name, locality_id, address, registered_by, status, reviewed_by, reviewed_at)"
                                + " values (?, ?, ?, ?, 'REJECTED', ?, now())",
                        "Rejected Pharmacy", localityId, "1 Main Street", staffUserId, adminUserId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pharmacy_rejection_reason_ck");
    }

    @Test
    void acceptsAnApprovedPharmacyWithItsReview() {
        jdbcTemplate.update(
                "insert into pharmacy (name, locality_id, address, registered_by, status, reviewed_by, reviewed_at)"
                        + " values (?, ?, ?, ?, 'APPROVED', ?, now())",
                "Approved Pharmacy", localityId, "1 Main Street", staffUserId, adminUserId);

        Integer approved = jdbcTemplate.queryForObject(
                "select count(*) from pharmacy where status = 'APPROVED'", Integer.class);
        assertThat(approved).isEqualTo(1);
    }

    private Long insertUser(String subject, String role) {
        return jdbcTemplate.queryForObject(
                "insert into app_user (subject, role) values (?, ?) returning id", Long.class, subject, role);
    }

    private UUID insertPharmacy(String name, String status) {
        return jdbcTemplate.queryForObject(
                "insert into pharmacy (name, locality_id, address, registered_by, status) values (?, ?, ?, ?, ?)"
                        + " returning id",
                UUID.class, name, localityId, "1 Main Street", staffUserId, status);
    }

    private void insertStaff(Long userId, UUID pharmacyId) {
        jdbcTemplate.update("insert into pharmacy_staff (user_id, pharmacy_id) values (?, ?)", userId, pharmacyId);
    }
}
