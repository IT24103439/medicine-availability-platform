package lk.medicineavailability.search;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises the public search endpoint through to PostgreSQL. Each test rolls back its data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, SearchEndpointIntegrationTest.FixedClockConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class SearchEndpointIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    @TestConfiguration
    static class FixedClockConfiguration {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Long userId;
    private Long peradeniya;
    private Long colombo;

    @BeforeEach
    void seedPlaces() {
        userId = jdbc.queryForObject(
                "insert into app_user (subject, role) values ('staff-subject', 'PHARMACY_STAFF') returning id",
                Long.class);
        peradeniya = locality("Kandy", "Peradeniya");
        colombo = locality("Colombo", "Fort");
    }

    // ---- matching -------------------------------------------------------------------------

    @Test
    void findsAPharmacyByPartOfTheMedicineNameIgnoringCase() throws Exception {
        UUID pharmacy = pharmacy("Hillside Chemists", peradeniya, "APPROVED");
        UUID medicine = medicine("Paracetamol", null, "500 mg", "tablet", true);
        listed(pharmacy, medicine, "AVAILABLE", NOW.minus(Duration.ofHours(1)));

        search("PARAC", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].pharmacyId").value(pharmacy.toString()))
                .andExpect(jsonPath("$.content[0].pharmacyName").value("Hillside Chemists"))
                .andExpect(jsonPath("$.content[0].address").value("72 Peradeniya Road"))
                .andExpect(jsonPath("$.content[0].localityName").value("Peradeniya"))
                .andExpect(jsonPath("$.content[0].districtName").value("Kandy"))
                .andExpect(jsonPath("$.content[0].medicineId").value(medicine.toString()))
                .andExpect(jsonPath("$.content[0].medicineName").value("Paracetamol"))
                .andExpect(jsonPath("$.content[0].strength").value("500 mg"))
                .andExpect(jsonPath("$.content[0].dosageForm").value("tablet"))
                .andExpect(jsonPath("$.content[0].status").value("AVAILABLE"));
    }

    @Test
    void findsAMedicineByItsGenericName() throws Exception {
        UUID medicine = medicine("Panadol", "Paracetamol", "500 mg", "tablet", true);
        listed(pharmacy("Hillside Chemists", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW);

        search("paracetamol", "")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].medicineName").value("Panadol"));
    }

    @Test
    void doesNotTreatPercentAndUnderscoreAsWildcards() throws Exception {
        listed(pharmacy("Hillside Chemists", peradeniya, "APPROVED"),
                medicine("Paracetamol", null, "500 mg", "tablet", true), "AVAILABLE", NOW);

        search("%%", "").andExpect(jsonPath("$.totalElements").value(0));
        search("p_r", "").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void filtersByLocalityOrDistrictName() throws Exception {
        UUID medicine = medicine("Paracetamol", null, "500 mg", "tablet", true);
        listed(pharmacy("Hillside Chemists", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW);
        listed(pharmacy("Fort Pharmacy", colombo, "APPROVED"), medicine, "AVAILABLE", NOW);

        search("paracetamol", "peradeniya")
                .andExpect(jsonPath("$.content[*].pharmacyName", contains("Hillside Chemists")));
        search("paracetamol", "Colombo")
                .andExpect(jsonPath("$.content[*].pharmacyName", contains("Fort Pharmacy")));
        search("paracetamol", "Galle").andExpect(jsonPath("$.content", empty()));
        search("paracetamol", "")
                .andExpect(jsonPath("$.content[*].pharmacyName",
                        containsInAnyOrder("Hillside Chemists", "Fort Pharmacy")));
    }

    // ---- who and what is visible ----------------------------------------------------------

    @Test
    void showsOnlyApprovedPharmacies() throws Exception {
        UUID medicine = medicine("Paracetamol", null, "500 mg", "tablet", true);
        listed(pharmacy("Approved One", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW);
        listed(pharmacy("Pending One", peradeniya, "PENDING"), medicine, "AVAILABLE", NOW);
        listed(pharmacy("Rejected One", peradeniya, "REJECTED"), medicine, "AVAILABLE", NOW);
        listed(pharmacy("Suspended One", peradeniya, "SUSPENDED"), medicine, "AVAILABLE", NOW);

        search("paracetamol", "")
                .andExpect(jsonPath("$.content[*].pharmacyName", contains("Approved One")));
    }

    @Test
    void hidesMedicinesThatAreNoLongerInTheCatalogue() throws Exception {
        listed(pharmacy("Hillside Chemists", peradeniya, "APPROVED"),
                medicine("Paracetamol", null, "500 mg", "tablet", false), "AVAILABLE", NOW);

        search("paracetamol", "").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void returnsNoQuantitiesOrInternalFields() throws Exception {
        listed(pharmacy("Hillside Chemists", peradeniya, "APPROVED"),
                medicine("Paracetamol", null, "500 mg", "tablet", true), "AVAILABLE", NOW);

        search("paracetamol", "")
                .andExpect(jsonPath("$.content[0].length()").value(11))
                .andExpect(jsonPath("$.content[0].quantity").doesNotExist())
                .andExpect(jsonPath("$.content[0].updatedBy").doesNotExist());
    }

    // ---- status and freshness -------------------------------------------------------------

    @Test
    void appliesTheFreshnessRuleToEveryResult() throws Exception {
        UUID medicine = medicine("Paracetamol", null, "500 mg", "tablet", true);
        listed(pharmacy("Fresh Available", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW.minus(Duration.ofHours(2)));
        listed(pharmacy("Fresh Unavailable", peradeniya, "APPROVED"), medicine, "UNAVAILABLE", NOW.minus(Duration.ofHours(2)));
        listed(pharmacy("Exactly Seventy Two", peradeniya, "APPROVED"), medicine, "UNAVAILABLE", NOW.minus(Duration.ofHours(72)));
        listed(pharmacy("Just Outdated", peradeniya, "APPROVED"), medicine, "UNAVAILABLE", NOW.minus(Duration.ofHours(72)).minusSeconds(1));
        listed(pharmacy("Long Outdated", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW.minus(Duration.ofDays(30)));

        search("paracetamol", "")
                .andExpect(jsonPath("$.content[?(@.pharmacyName=='Fresh Available')].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.content[?(@.pharmacyName=='Fresh Unavailable')].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.content[?(@.pharmacyName=='Exactly Seventy Two')].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.content[?(@.pharmacyName=='Just Outdated')].status").value("UNKNOWN"))
                .andExpect(jsonPath("$.content[?(@.pharmacyName=='Long Outdated')].status").value("UNKNOWN"));
    }

    @Test
    void ordersAvailableThenUnavailableThenUnknownAndNewestFirstWithinEach() throws Exception {
        UUID medicine = medicine("Paracetamol", null, "500 mg", "tablet", true);
        listed(pharmacy("Unknown Newer", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW.minus(Duration.ofDays(4)));
        listed(pharmacy("Unknown Older", peradeniya, "APPROVED"), medicine, "UNAVAILABLE", NOW.minus(Duration.ofDays(9)));
        listed(pharmacy("Unavailable", peradeniya, "APPROVED"), medicine, "UNAVAILABLE", NOW.minus(Duration.ofHours(1)));
        listed(pharmacy("Available Older", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW.minus(Duration.ofHours(30)));
        listed(pharmacy("Available Newer", peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW.minus(Duration.ofHours(3)));

        search("paracetamol", "")
                .andExpect(jsonPath("$.content[*].pharmacyName", contains(
                        "Available Newer", "Available Older", "Unavailable", "Unknown Newer", "Unknown Older")));
    }

    // ---- pagination -----------------------------------------------------------------------

    @Test
    void paginatesInTheSameOrderAndReportsTotals() throws Exception {
        UUID medicine = medicine("Paracetamol", null, "500 mg", "tablet", true);
        for (int i = 1; i <= 5; i++) {
            listed(pharmacy("Pharmacy " + i, peradeniya, "APPROVED"), medicine, "AVAILABLE", NOW.minus(Duration.ofHours(i)));
        }

        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("size", "2").param("page", "0"))
                .andExpect(jsonPath("$.content[*].pharmacyName", contains("Pharmacy 1", "Pharmacy 2")))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("size", "2").param("page", "2"))
                .andExpect(jsonPath("$.content[*].pharmacyName", contains("Pharmacy 5")));
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("size", "2").param("page", "9"))
                .andExpect(jsonPath("$.content", empty()))
                .andExpect(jsonPath("$.totalElements").value(5));
    }

    @Test
    void usesTwentyPerPageByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol"))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    void answersAnEmptyListWhenNothingMatches() throws Exception {
        search("nothing-like-this", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    // ---- validation -----------------------------------------------------------------------

    @Test
    void rejectsAMissingOrTooShortOrTooLongMedicine() throws Exception {
        mockMvc.perform(get("/api/v1/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        search("a", "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("medicine"));
        search(" a ", "").andExpect(status().isBadRequest());
        search("x".repeat(101), "").andExpect(status().isBadRequest());
        search("x".repeat(100), "").andExpect(status().isOk());
    }

    @Test
    void rejectsATooLongLocation() throws Exception {
        search("paracetamol", "x".repeat(101))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("location"));
    }

    @Test
    void rejectsAnInvalidPageOrSize() throws Exception {
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("size", "51"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol").param("size", "50"))
                .andExpect(status().isOk());
    }

    @Test
    void treatsInjectionTextAsPlainText() throws Exception {
        search("'; drop table medicine; --", "").andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        // The table still exists and is still queryable.
        jdbc.queryForObject("select count(*) from medicine", Integer.class);
    }

    // ---- helpers --------------------------------------------------------------------------

    private ResultActions search(String medicine, String location) throws Exception {
        return mockMvc.perform(get("/api/v1/search").param("medicine", medicine).param("location", location));
    }

    private Long locality(String district, String name) {
        return jdbc.queryForObject(
                "insert into locality (district_id, name) select id, ? from district where name = ? returning id",
                Long.class, name, district);
    }

    private UUID pharmacy(String name, Long localityId, String status) {
        boolean decided = !status.equals("PENDING");
        return jdbc.queryForObject(
                "insert into pharmacy (name, locality_id, address, status, registered_by, reviewed_by, reviewed_at,"
                        + " rejection_reason) values (?, ?, '72 Peradeniya Road', ?, ?, ?, ?, ?) returning id",
                UUID.class, name, localityId, status, userId, decided ? userId : null,
                decided ? java.sql.Timestamp.from(NOW) : null, status.equals("REJECTED") ? "Incomplete details" : null);
    }

    private UUID medicine(String name, String generic, String strength, String form, boolean active) {
        return jdbc.queryForObject(
                "insert into medicine (name, generic_name, strength, dosage_form, active) values (?, ?, ?, ?, ?)"
                        + " returning id",
                UUID.class, name, generic, strength, form, active);
    }

    private void listed(UUID pharmacy, UUID medicine, String status, Instant confirmedAt) {
        jdbc.update(
                "insert into availability (pharmacy_id, medicine_id, status, last_confirmed_at, updated_by)"
                        + " values (?, ?, ?, ?, ?)",
                pharmacy, medicine, status, java.sql.Timestamp.from(confirmedAt), userId);
    }
}
