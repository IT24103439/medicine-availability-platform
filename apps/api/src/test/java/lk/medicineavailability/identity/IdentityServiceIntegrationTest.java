package lk.medicineavailability.identity;

import static org.assertj.core.api.Assertions.assertThat;

import lk.medicineavailability.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, IdentityService.class})
@Testcontainers(disabledWithoutDocker = true)
class IdentityServiceIntegrationTest {

    @Autowired
    private IdentityService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void findsTheRoleOfAKnownSubject() {
        jdbc.update("insert into app_user (subject, role) values ('staff-1', 'PHARMACY_STAFF')");

        assertThat(service.findBySubject("staff-1"))
                .hasValueSatisfying(user -> {
                    assertThat(user.subject()).isEqualTo("staff-1");
                    assertThat(user.role()).isEqualTo(Role.PHARMACY_STAFF);
                    assertThat(user.id()).isNotNull();
                });
    }

    @Test
    void findsNothingForAnUnknownSubject() {
        assertThat(service.findBySubject("nobody")).isEmpty();
    }

    @Test
    void createsTheAdministratorWhenAbsent() {
        service.ensureAdministrator("first-admin");

        assertThat(service.findBySubject("first-admin")).hasValueSatisfying(user -> assertThat(user.role()).isEqualTo(Role.ADMIN));
    }

    @Test
    void doesNotCreateASecondRecordWhenRunAgain() {
        service.ensureAdministrator("first-admin");
        service.ensureAdministrator("first-admin");

        assertThat(jdbc.queryForObject("select count(*) from app_user where subject = 'first-admin'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void promotesAnExistingUserNamedAsAdministrator() {
        jdbc.update("insert into app_user (subject, role) values ('staff-1', 'PHARMACY_STAFF')");

        service.ensureAdministrator("staff-1");

        assertThat(service.findBySubject("staff-1")).hasValueSatisfying(user -> assertThat(user.role()).isEqualTo(Role.ADMIN));
    }

    @Test
    void registersANewSubjectAsPharmacyStaff() {
        UserAccount account = service.registerStaff("new-person");

        assertThat(account.role()).isEqualTo(Role.PHARMACY_STAFF);
        assertThat(service.findBySubject("new-person")).contains(account);
    }

    @Test
    void keepsTheExistingRoleWhenRegisteringAKnownSubject() {
        service.ensureAdministrator("boss");

        assertThat(service.registerStaff("boss").role()).isEqualTo(Role.ADMIN);
        assertThat(jdbc.queryForObject("select count(*) from app_user where subject = 'boss'", Integer.class))
                .isEqualTo(1);
    }
}
