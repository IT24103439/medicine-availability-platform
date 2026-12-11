package lk.medicineavailability.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import lk.medicineavailability.location.domain.District;
import lk.medicineavailability.location.domain.Locality;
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
class LocationSchemaIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void seedsAllTwentyFiveDistricts() {
        Integer districts = jdbcTemplate.queryForObject("select count(*) from district", Integer.class);
        Integer nuwaraEliya = jdbcTemplate.queryForObject(
                "select count(*) from district where name = 'Nuwara Eliya'", Integer.class);

        assertThat(districts).isEqualTo(25);
        assertThat(nuwaraEliya).isEqualTo(1);
    }

    @Test
    void mapsLocalityToItsDistrict() {
        District kandy = district("Kandy");
        Locality saved = new Locality(kandy, "Peradeniya");
        entityManager.persist(saved);
        entityManager.flush();
        entityManager.clear();

        Locality loaded = entityManager.find(Locality.class, saved.getId());

        assertThat(loaded.getName()).isEqualTo("Peradeniya");
        assertThat(loaded.getDistrict().getName()).isEqualTo("Kandy");
    }

    @Test
    void rejectsTheSameLocalityNameTwiceInOneDistrictIgnoringCase() {
        Long kandyId = districtId("Kandy");
        insertLocality(kandyId, "Katugastota");

        assertThatThrownBy(() -> insertLocality(kandyId, "katugastota"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("locality_district_name_uk");
    }

    @Test
    void allowsTheSameLocalityNameInDifferentDistricts() {
        insertLocality(districtId("Kandy"), "Ambagamuwa");
        insertLocality(districtId("Nuwara Eliya"), "Ambagamuwa");

        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from locality where name = 'Ambagamuwa'", Integer.class);
        assertThat(count).isEqualTo(2);
    }

    @Test
    void rejectsABlankLocalityName() {
        assertThatThrownBy(() -> insertLocality(districtId("Galle"), "   "))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("locality_name_not_blank_ck");
    }

    @Test
    void rejectsALocalityInAnUnknownDistrict() {
        assertThatThrownBy(() -> insertLocality(999_999L, "Nowhere"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("locality_district_fk");
    }

    private District district(String name) {
        return entityManager
                .createQuery("select d from District d where d.name = :name", District.class)
                .setParameter("name", name)
                .getSingleResult();
    }

    private Long districtId(String name) {
        return jdbcTemplate.queryForObject("select id from district where name = ?", Long.class, name);
    }

    private void insertLocality(Long districtId, String name) {
        jdbcTemplate.update("insert into locality (district_id, name) values (?, ?)", districtId, name);
    }
}
