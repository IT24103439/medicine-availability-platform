package lk.medicineavailability.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.identity.domain.AppUser;
import lk.medicineavailability.identity.domain.Role;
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
class IdentitySchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesAUserWithRoleAndCreationTime() {
        AppUser saved = new AppUser("subject-1", Role.PHARMACY_STAFF);
        entityManager.persist(saved);
        entityManager.flush();
        entityManager.clear();

        AppUser loaded = entityManager.find(AppUser.class, saved.getId());

        assertThat(loaded.getSubject()).isEqualTo("subject-1");
        assertThat(loaded.getRole()).isEqualTo(Role.PHARMACY_STAFF);
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    @Test
    void rejectsADuplicateSubject() {
        insertUser("subject-2", "ADMIN");

        assertThatThrownBy(() -> insertUser("subject-2", "PHARMACY_STAFF"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_user_subject_uk");
    }

    @Test
    void rejectsAnUnknownRole() {
        assertThatThrownBy(() -> insertUser("subject-3", "SUPERUSER"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_user_role_ck");
    }

    @Test
    void rejectsABlankSubject() {
        assertThatThrownBy(() -> insertUser(" ", "ADMIN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_user_subject_not_blank_ck");
    }

    private void insertUser(String subject, String role) {
        jdbcTemplate.update("insert into app_user (subject, role) values (?, ?)", subject, role);
    }
}
