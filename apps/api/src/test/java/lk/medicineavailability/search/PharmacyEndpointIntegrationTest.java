package lk.medicineavailability.search;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.PublicTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises the public pharmacy endpoints through to PostgreSQL. Each test rolls back its data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, FixedClockTestConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PharmacyEndpointIntegrationTest {

    private static final Instant NOW = FixedClockTestConfiguration.NOW;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private PublicTestData data;
    private Long peradeniya;

    @BeforeEach
    void seedPlaces() {
        data = new PublicTestData(jdbc, NOW);
        peradeniya = data.locality("Kandy", "Peradeniya");
    }

    // ---- details --------------------------------------------------------------------------

    @Test
    void returnsTheDetailsOfAnApprovedPharmacy() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED", "+94 81 238 1234");

        mockMvc.perform(get("/api/v1/pharmacies/{id}", pharmacy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pharmacy.toString()))
                .andExpect(jsonPath("$.name").value("Hillside Chemists"))
                .andExpect(jsonPath("$.address").value("72 Peradeniya Road"))
                .andExpect(jsonPath("$.phone").value("+94 81 238 1234"))
                .andExpect(jsonPath("$.localityName").value("Peradeniya"))
                .andExpect(jsonPath("$.districtName").value("Kandy"));
    }

    @Test
    void returnsANullPhoneWhenThePharmacyHasNone() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");

        mockMvc.perform(get("/api/v1/pharmacies/{id}", pharmacy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value((Object) null));
    }

    @Test
    void exposesNoInternalFields() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");

        mockMvc.perform(get("/api/v1/pharmacies/{id}", pharmacy))
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.registeredBy").doesNotExist())
                .andExpect(jsonPath("$.reviewedBy").doesNotExist())
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());
    }

    @Test
    void answersNotFoundForAPharmacyThatDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/v1/pharmacies/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"));
    }

    @Test
    void answersNotFoundForAPharmacyThatIsNotApproved() throws Exception {
        for (String state : new String[] {"PENDING", "REJECTED", "SUSPENDED"}) {
            UUID pharmacy = data.pharmacy(state + " Pharmacy", peradeniya, state);

            mockMvc.perform(get("/api/v1/pharmacies/{id}", pharmacy))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"));
        }
    }

    @Test
    void rejectsAnIdThatIsNotAUuid() throws Exception {
        mockMvc.perform(get("/api/v1/pharmacies/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    // ---- availability ---------------------------------------------------------------------

    @Test
    void listsTheMedicinesOfAPharmacyWithFreshnessApplied() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");
        UUID paracetamol = data.medicine("Paracetamol", null, "500 mg", "tablet", true);
        UUID amoxicillin = data.medicine("Amoxicillin", null, "250 mg", "capsule", true);
        UUID cetirizine = data.medicine("Cetirizine", null, null, null, true);
        data.listed(pharmacy, paracetamol, "AVAILABLE", NOW.minus(Duration.ofHours(2)));
        data.listed(pharmacy, amoxicillin, "UNAVAILABLE", NOW.minus(Duration.ofHours(72)));
        data.listed(pharmacy, cetirizine, "UNAVAILABLE", NOW.minus(Duration.ofHours(72)).minusSeconds(1));

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].medicineName", contains("Amoxicillin", "Cetirizine", "Paracetamol")))
                .andExpect(jsonPath("$.content[0].medicineId").value(amoxicillin.toString()))
                .andExpect(jsonPath("$.content[0].strength").value("250 mg"))
                .andExpect(jsonPath("$.content[0].dosageForm").value("capsule"))
                .andExpect(jsonPath("$.content[0].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.content[1].status").value("UNKNOWN"))
                .andExpect(jsonPath("$.content[1].strength").value((Object) null))
                .andExpect(jsonPath("$.content[2].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.content[2].lastConfirmedAt").value("2026-12-12T08:00:00Z"));
    }

    @Test
    void listsOnlyThatPharmacysMedicinesAndOnlyActiveOnes() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");
        UUID other = data.pharmacy("Other Pharmacy", peradeniya, "APPROVED");
        UUID listedHere = data.medicine("Paracetamol", null, "500 mg", "tablet", true);
        UUID listedElsewhere = data.medicine("Ibuprofen", null, "200 mg", "tablet", true);
        UUID withdrawn = data.medicine("Withdrawn Syrup", null, null, null, false);
        data.listed(pharmacy, listedHere, "AVAILABLE", NOW);
        data.listed(pharmacy, withdrawn, "AVAILABLE", NOW);
        data.listed(other, listedElsewhere, "AVAILABLE", NOW);

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy))
                .andExpect(jsonPath("$.content[*].medicineName", contains("Paracetamol")))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void returnsNoQuantitiesOrInternalFields() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");
        data.listed(pharmacy, data.medicine("Paracetamol", null, "500 mg", "tablet", true), "AVAILABLE", NOW);

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy))
                .andExpect(jsonPath("$.content[0].length()").value(6))
                .andExpect(jsonPath("$.content[0].quantity").doesNotExist())
                .andExpect(jsonPath("$.content[0].updatedBy").doesNotExist());
    }

    @Test
    void answersAnEmptyListForAnApprovedPharmacyWithNoMedicines() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void paginatesTheMedicineList() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");
        for (String name : new String[] {"Alpha", "Bravo", "Charlie", "Delta", "Echo"}) {
            data.listed(pharmacy, data.medicine(name, null, null, null, true), "AVAILABLE", NOW);
        }

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.content[*].medicineName", contains("Charlie", "Delta")))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void rejectsAnInvalidPageOrSize() throws Exception {
        UUID pharmacy = data.pharmacy("Hillside Chemists", peradeniya, "APPROVED");

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy).param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy).param("size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pharmacy).param("size", "51"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void doesNotListTheMedicinesOfAPharmacyThatIsNotApproved() throws Exception {
        UUID pending = data.pharmacy("Pending One", peradeniya, "PENDING");
        data.listed(pending, data.medicine("Paracetamol", null, "500 mg", "tablet", true), "AVAILABLE", NOW);

        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", pending))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/pharmacies/{id}/availability", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }
}
