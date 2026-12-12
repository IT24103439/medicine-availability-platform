package lk.medicineavailability.availability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.availability.domain.Availability;
import lk.medicineavailability.availability.domain.AvailabilityId;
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
class AvailabilitySchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private UUID pharmacyId;
    private UUID medicineId;
    private Long userId;

    @BeforeEach
    void createReferencedRows() {
        userId = jdbcTemplate.queryForObject(
                "insert into app_user (subject, role) values ('staff-subject', 'PHARMACY_STAFF') returning id",
                Long.class);
        Long localityId = jdbcTemplate.queryForObject(
                "insert into locality (district_id, name) select id, 'Peradeniya' from district where name = 'Kandy'"
                        + " returning id",
                Long.class);
        pharmacyId = jdbcTemplate.queryForObject(
                "insert into pharmacy (name, locality_id, address, registered_by) values (?, ?, ?, ?) returning id",
                UUID.class, "Hillside Chemists", localityId, "72 Peradeniya Road", userId);
        medicineId = jdbcTemplate.queryForObject(
                "insert into medicine (name, strength, dosage_form) values ('Paracetamol', '500 mg', 'tablet')"
                        + " returning id",
                UUID.class);
    }

    @Test
    void savesAndReloadsAnAvailabilityRecord() {
        Instant confirmedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        AvailabilityId id = new AvailabilityId(pharmacyId, medicineId);
        entityManager.persist(new Availability(id, AvailabilityStatus.AVAILABLE, confirmedAt, userId));
        entityManager.flush();
        entityManager.clear();

        Availability loaded = entityManager.find(Availability.class, id);

        assertThat(loaded.getStatus()).isEqualTo(AvailabilityStatus.AVAILABLE);
        assertThat(loaded.getLastConfirmedAt()).isEqualTo(confirmedAt);
        assertThat(loaded.getUpdatedBy()).isEqualTo(userId);
    }

    @Test
    void keepsOneRecordPerPharmacyAndMedicine() {
        insertAvailability(pharmacyId, medicineId, "AVAILABLE");

        assertThatThrownBy(() -> insertAvailability(pharmacyId, medicineId, "UNAVAILABLE"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("availability_pk");
    }

    @Test
    void rejectsTheUnknownStatusBecauseItIsNeverStored() {
        assertThatThrownBy(() -> insertAvailability(pharmacyId, medicineId, "UNKNOWN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("availability_status_ck");
    }

    @Test
    void rejectsAnUnknownPharmacy() {
        assertThatThrownBy(() -> insertAvailability(UUID.randomUUID(), medicineId, "AVAILABLE"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("availability_pharmacy_fk");
    }

    @Test
    void rejectsAnUnknownMedicine() {
        assertThatThrownBy(() -> insertAvailability(pharmacyId, UUID.randomUUID(), "AVAILABLE"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("availability_medicine_fk");
    }

    @Test
    void requiresAConfirmationTime() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "insert into availability (pharmacy_id, medicine_id, status, last_confirmed_at, updated_by)"
                                + " values (?, ?, 'AVAILABLE', null, ?)",
                        pharmacyId, medicineId, userId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("last_confirmed_at");
    }

    private void insertAvailability(UUID pharmacy, UUID medicine, String status) {
        jdbcTemplate.update(
                "insert into availability (pharmacy_id, medicine_id, status, last_confirmed_at, updated_by)"
                        + " values (?, ?, ?, now(), ?)",
                pharmacy, medicine, status, userId);
    }
}
