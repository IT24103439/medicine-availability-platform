package lk.medicineavailability.availability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.PublicTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Staff management of their own pharmacy's availability through the real security chain and
 * PostgreSQL. The pharmacy is found from the signed-in person; the requests never name one.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, AvailabilityManagementIntegrationTest.FixedClock.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class AvailabilityManagementIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
    private static final String BASE = "/api/v1/me/pharmacy/availability";
    private static final String AVAILABLE = "{\"status\":\"AVAILABLE\"}";
    private static final String UNAVAILABLE = "{\"status\":\"UNAVAILABLE\"}";

    @TestConfiguration
    static class FixedClock {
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

    @Autowired
    private EntityManager entityManager;

    private PublicTestData data;
    private Long locality;
    private UUID pharmacy;
    private UUID panadol;

    @BeforeEach
    void seed() {
        data = new PublicTestData(jdbc, NOW);
        locality = data.locality("Kandy", "Peradeniya");
        pharmacy = data.pharmacy("Hillside Chemists", locality, "APPROVED");
        link("staff-subject", pharmacy);
        panadol = data.medicine("Panadol", "Paracetamol", "500 mg", "Tablet", true);
    }

    private void link(String subject, UUID pharmacyId) {
        jdbc.update(
                "insert into pharmacy_staff (user_id, pharmacy_id) values ((select id from app_user where subject = ?), ?)",
                subject, pharmacyId);
    }

    private UUID otherPharmacyWithStaff() {
        jdbc.update("insert into app_user (subject, role) values ('other-staff', 'PHARMACY_STAFF')");
        UUID other = data.pharmacy("Lakeside Pharmacy", locality, "APPROVED");
        link("other-staff", other);
        return other;
    }

    private static RequestPostProcessor as(String subject) {
        return jwt().jwt(token -> token.subject(subject));
    }

    private ResultActions act(String method, String path, String subject, String json) throws Exception {
        MockHttpServletRequestBuilder request =
                switch (method) {
                    case "GET" -> get(path);
                    case "PUT" -> put(path).contentType(MediaType.APPLICATION_JSON);
                    case "DELETE" -> delete(path);
                    default -> post(path).contentType(MediaType.APPLICATION_JSON);
                };
        if (json != null) {
            request.content(json);
        }
        ResultActions result = mockMvc.perform(request.with(as(subject)));
        // Pending changes are written so that rows can be read by SQL, and the cache is dropped so later reads see them.
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private Map<String, Object> row(UUID pharmacyId, UUID medicineId) {
        return jdbc.queryForMap(
                "select * from availability where pharmacy_id = ? and medicine_id = ?", pharmacyId, medicineId);
    }

    private int listingCount() {
        return jdbc.queryForObject("select count(*) from availability", Integer.class);
    }

    private Instant confirmedAt(UUID pharmacyId, UUID medicineId) {
        return ((Timestamp) row(pharmacyId, medicineId).get("last_confirmed_at")).toInstant();
    }

    private String item(UUID medicineId) {
        return BASE + "/" + medicineId;
    }

    // Authentication and role

    @Test
    void refusesEveryEndpointWithoutAToken() throws Exception {
        data.listed(pharmacy, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(1)));
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(item(panadol)).contentType(MediaType.APPLICATION_JSON).content(UNAVAILABLE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(post(item(panadol) + "/confirm")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(item(panadol))).andExpect(status().isUnauthorized());
        assertThat(row(pharmacy, panadol).get("status")).isEqualTo("AVAILABLE");
    }

    @Test
    void refusesAnAdministrator() throws Exception {
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");
        act("GET", BASE, "admin-1", null).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        act("PUT", item(panadol), "admin-1", AVAILABLE).andExpect(status().isForbidden());
        act("POST", item(panadol) + "/confirm", "admin-1", null).andExpect(status().isForbidden());
        act("DELETE", item(panadol), "admin-1", null).andExpect(status().isForbidden());
        assertThat(listingCount()).isZero();
    }

    @Test
    void tellsStaffWithoutAPharmacyAndStrangersThatNothingIsRegistered() throws Exception {
        jdbc.update("insert into app_user (subject, role) values ('no-pharmacy', 'PHARMACY_STAFF')");
        for (String subject : new String[] {"no-pharmacy", "nobody-knows-me"}) {
            act("GET", BASE, subject, null)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PHARMACY_NOT_REGISTERED"));
            act("PUT", item(panadol), subject, AVAILABLE).andExpect(status().isNotFound());
        }
        assertThat(listingCount()).isZero();
    }

    @Test
    void refusesAPharmacyThatIsNotApproved() throws Exception {
        for (String state : new String[] {"PENDING", "REJECTED", "SUSPENDED"}) {
            jdbc.update("update pharmacy set status = ?, reviewed_by = ?, reviewed_at = ?, rejection_reason = ? where id = ?",
                    state,
                    state.equals("PENDING") ? null : jdbc.queryForObject("select id from app_user where subject = 'staff-subject'", Long.class),
                    state.equals("PENDING") ? null : Timestamp.from(NOW),
                    state.equals("REJECTED") ? "Incomplete details" : null,
                    pharmacy);
            act("GET", BASE, "staff-subject", null)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PHARMACY_NOT_APPROVED"));
            act("PUT", item(panadol), "staff-subject", AVAILABLE).andExpect(status().isConflict());
            act("POST", item(panadol) + "/confirm", "staff-subject", null).andExpect(status().isConflict());
            act("DELETE", item(panadol), "staff-subject", null).andExpect(status().isConflict());
        }
        assertThat(listingCount()).isZero();
    }

    // Set a status

    @Test
    void listsAMedicineForTheFirstTime() throws Exception {
        act("PUT", item(panadol), "staff-subject", AVAILABLE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medicineId").value(panadol.toString()))
                .andExpect(jsonPath("$.medicineName").value("Panadol"))
                .andExpect(jsonPath("$.genericName").value("Paracetamol"))
                .andExpect(jsonPath("$.strength").value("500 mg"))
                .andExpect(jsonPath("$.dosageForm").value("Tablet"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.publicStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.lastConfirmedAt").value("2026-12-12T10:00:00Z"));

        Map<String, Object> saved = row(pharmacy, panadol);
        assertThat(saved.get("status")).isEqualTo("AVAILABLE");
        assertThat(confirmedAt(pharmacy, panadol)).isEqualTo(NOW);
        assertThat(saved.get("updated_by"))
                .isEqualTo(jdbc.queryForObject("select id from app_user where subject = 'staff-subject'", Long.class));
    }

    @Test
    void changesTheStatusAndRestartsTheConfirmationClock() throws Exception {
        data.listed(pharmacy, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(80)));

        act("PUT", item(panadol), "staff-subject", UNAVAILABLE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.publicStatus").value("UNAVAILABLE"));

        assertThat(listingCount()).isEqualTo(1);
        assertThat(row(pharmacy, panadol).get("status")).isEqualTo("UNAVAILABLE");
        assertThat(confirmedAt(pharmacy, panadol)).isEqualTo(NOW);
    }

    @Test
    void refusesAMissingOrUnknownStatus() throws Exception {
        for (String body : new String[] {"{}", "{\"status\":\"UNKNOWN\"}", "{\"status\":\"MAYBE\"}", "{\"status\":null}", ""}) {
            act("PUT", item(panadol), "staff-subject", body).andExpect(status().isBadRequest());
        }
        act("PUT", BASE + "/not-a-uuid", "staff-subject", AVAILABLE).andExpect(status().isBadRequest());
        assertThat(listingCount()).isZero();
    }

    @Test
    void refusesAnUnknownOrInactiveMedicine() throws Exception {
        UUID retired = data.medicine("Old brand", null, null, null, false);

        for (UUID id : new UUID[] {UUID.randomUUID(), retired}) {
            act("PUT", item(id), "staff-subject", AVAILABLE)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("MEDICINE_NOT_FOUND"));
        }
        assertThat(listingCount()).isZero();
    }

    @Test
    void neverTouchesAnotherPharmacysListing() throws Exception {
        UUID other = otherPharmacyWithStaff();
        data.listed(pharmacy, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(5)));

        act("PUT", item(panadol), "other-staff", UNAVAILABLE).andExpect(status().isOk());

        assertThat(row(other, panadol).get("status")).isEqualTo("UNAVAILABLE");
        assertThat(row(pharmacy, panadol).get("status")).isEqualTo("AVAILABLE");
        assertThat(confirmedAt(pharmacy, panadol)).isEqualTo(NOW.minus(Duration.ofHours(5)));
    }

    @Test
    void showsUpInThePublicAvailabilityOfThePharmacy() throws Exception {
        act("PUT", item(panadol), "staff-subject", AVAILABLE).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/pharmacies/" + pharmacy + "/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].medicineName").value("Panadol"))
                .andExpect(jsonPath("$.content[0].status").value("AVAILABLE"));
    }

    // Confirm unchanged

    @Test
    void confirmsTheCurrentStatusWithoutChangingIt() throws Exception {
        data.listed(pharmacy, panadol, "UNAVAILABLE", NOW.minus(Duration.ofHours(100)));

        act("POST", item(panadol) + "/confirm", "staff-subject", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.publicStatus").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.lastConfirmedAt").value("2026-12-12T10:00:00Z"));

        assertThat(row(pharmacy, panadol).get("status")).isEqualTo("UNAVAILABLE");
        assertThat(confirmedAt(pharmacy, panadol)).isEqualTo(NOW);
    }

    @Test
    void cannotConfirmAMedicineThePharmacyDoesNotList() throws Exception {
        UUID other = otherPharmacyWithStaff();
        data.listed(other, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(1)));

        act("POST", item(panadol) + "/confirm", "staff-subject", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AVAILABILITY_NOT_FOUND"));
        assertThat(confirmedAt(other, panadol)).isEqualTo(NOW.minus(Duration.ofHours(1)));
    }

    // Stop listing

    @Test
    void stopsListingAMedicineAndLeavesOthersAlone() throws Exception {
        UUID other = otherPharmacyWithStaff();
        data.listed(pharmacy, panadol, "AVAILABLE", NOW);
        data.listed(other, panadol, "AVAILABLE", NOW);

        act("DELETE", item(panadol), "staff-subject", null).andExpect(status().isNoContent());

        assertThat(listingCount()).isEqualTo(1);
        assertThat(row(other, panadol).get("status")).isEqualTo("AVAILABLE");
        act("DELETE", item(panadol), "staff-subject", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AVAILABILITY_NOT_FOUND"));
    }

    // List

    @Test
    void listsOnlyThisPharmacysMedicinesOldestConfirmationFirst() throws Exception {
        UUID brufen = data.medicine("Brufen", "Ibuprofen", "400 mg", "Tablet", true);
        UUID zinc = data.medicine("Zinc", null, null, null, true);
        UUID other = otherPharmacyWithStaff();
        data.listed(pharmacy, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(2)));
        data.listed(pharmacy, brufen, "UNAVAILABLE", NOW.minus(Duration.ofHours(90)));
        data.listed(other, zinc, "AVAILABLE", NOW);

        act("GET", BASE, "staff-subject", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].medicineName", contains("Brufen", "Panadol")))
                .andExpect(jsonPath("$.content[0].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.content[0].genericName").value("Ibuprofen"));
    }

    @Test
    void marksAnOutdatedConfirmationAsUnknownWhileKeepingTheStoredStatus() throws Exception {
        data.listed(pharmacy, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(73)));

        act("GET", BASE, "staff-subject", null)
                .andExpect(jsonPath("$.content[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.content[0].publicStatus").value("UNKNOWN"));
    }

    @Test
    void keepsShowingAMedicineThatWasRetiredFromTheCatalogue() throws Exception {
        UUID retired = data.medicine("Old brand", null, null, null, false);
        data.listed(pharmacy, retired, "AVAILABLE", NOW);

        act("GET", BASE, "staff-subject", null)
                .andExpect(jsonPath("$.content[0].medicineName").value("Old brand"))
                .andExpect(jsonPath("$.content[0].medicineActive").value(false));
    }

    @Test
    void pagesTheListAndCapsThePageSize() throws Exception {
        for (int hours = 1; hours <= 5; hours++) {
            UUID medicine = data.medicine("Medicine " + hours, null, null, null, true);
            data.listed(pharmacy, medicine, "AVAILABLE", NOW.minus(Duration.ofHours(hours)));
        }

        act("GET", BASE + "?size=2&page=1", "staff-subject", null)
                .andExpect(jsonPath("$.content[*].medicineName", contains("Medicine 3", "Medicine 2")))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
        act("GET", BASE + "?size=51", "staff-subject", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?size=0", "staff-subject", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?page=-1", "staff-subject", null).andExpect(status().isBadRequest());
    }

    @Test
    void returnsAnEmptyListForAPharmacyWithNoMedicines() throws Exception {
        act("GET", BASE, "staff-subject", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }
}
