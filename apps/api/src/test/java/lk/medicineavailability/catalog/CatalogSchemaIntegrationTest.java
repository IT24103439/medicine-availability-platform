package lk.medicineavailability.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.util.List;
import lk.medicineavailability.catalog.domain.Medicine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class CatalogSchemaIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesAMedicineWithGeneratedIdAndDefaults() {
        Medicine saved = new Medicine("Paracetamol", "Paracetamol", "500 mg", "tablet");
        entityManager.persist(saved);
        entityManager.flush();
        entityManager.clear();

        Medicine loaded = entityManager.find(Medicine.class, saved.getId());

        assertThat(loaded.getId()).isNotNull();
        assertThat(loaded.getName()).isEqualTo("Paracetamol");
        assertThat(loaded.getStrength()).isEqualTo("500 mg");
        assertThat(loaded.isActive()).isTrue();
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    @Test
    void rejectsTheSameMedicineTwiceIgnoringCase() {
        insertMedicine("Amoxicillin", "250 mg", "capsule");

        assertThatThrownBy(() -> insertMedicine("AMOXICILLIN", "250 MG", "Capsule"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("medicine_identity_uk");
    }

    @Test
    void treatsMissingStrengthAndFormAsPartOfTheIdentity() {
        insertMedicine("Oral rehydration salts", null, null);

        assertThatThrownBy(() -> insertMedicine("oral rehydration salts", null, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("medicine_identity_uk");
    }

    @Test
    void allowsTheSameNameWithADifferentStrengthOrForm() {
        insertMedicine("Metformin", "500 mg", "tablet");
        insertMedicine("Metformin", "850 mg", "tablet");
        insertMedicine("Metformin", "500 mg", "extended-release tablet");

        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from medicine where name = 'Metformin'", Integer.class);
        assertThat(count).isEqualTo(3);
    }

    @Test
    void rejectsABlankName() {
        assertThatThrownBy(() -> insertMedicine("  ", null, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("medicine_name_not_blank_ck");
    }

    @Test
    void rejectsABlankStrength() {
        assertThatThrownBy(() -> insertMedicine("Losartan", " ", "tablet"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("medicine_strength_not_blank_ck");
    }

    @Test
    void findsANameDespiteASpellingMistakeThroughTheTrigramIndex() {
        insertMedicine("Paracetamol", "120 mg/5 ml", "syrup");
        insertMedicine("Salbutamol", "100 mcg", "inhaler");

        List<String> matches = jdbcTemplate.queryForList(
                "select name from medicine where name % ?", String.class, "paracetmol");
        String indexDefinition = jdbcTemplate.queryForObject(
                "select indexdef from pg_indexes where indexname = 'medicine_name_trgm_idx'", String.class);

        assertThat(matches).containsExactly("Paracetamol");
        assertThat(indexDefinition).contains("USING gin").contains("gin_trgm_ops");
    }

    private void insertMedicine(String name, String strength, String dosageForm) {
        jdbcTemplate.update(
                "insert into medicine (name, strength, dosage_form) values (?, ?, ?)", name, strength, dosageForm);
    }
}
