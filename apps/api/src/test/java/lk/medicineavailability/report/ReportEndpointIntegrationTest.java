package lk.medicineavailability.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.PublicTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises report submission through to PostgreSQL. Each test rolls back its data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class ReportEndpointIntegrationTest {

    private static final String DESCRIPTION = "The shop said it had no stock today.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private PublicTestData data;
    private Long locality;
    private UUID pharmacyId;
    private UUID medicineId;

    @BeforeEach
    void seed() {
        data = new PublicTestData(jdbc, Instant.now());
        locality = data.locality("Kandy", "Peradeniya");
        pharmacyId = data.pharmacy("Hillside Chemists", locality, "APPROVED");
        medicineId = data.medicine("Paracetamol", null, "500 mg", "tablet", true);
    }

    @Test
    void storesAnOpenReportAndAnswersCreated() throws Exception {
        submit(body(pharmacyId, medicineId, "INCORRECT_AVAILABILITY", DESCRIPTION))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/reports/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.length()").value(1));

        Map<String, Object> row = jdbc.queryForMap("select * from report");
        assertThat(row.get("pharmacy_id")).isEqualTo(pharmacyId);
        assertThat(row.get("medicine_id")).isEqualTo(medicineId);
        assertThat(row.get("report_type")).isEqualTo("INCORRECT_AVAILABILITY");
        assertThat(row.get("description")).isEqualTo(DESCRIPTION);
        assertThat(row.get("status")).isEqualTo("OPEN");
        assertThat(row.get("resolved_by")).isNull();
    }

    @Test
    void pointsTheLocationAtTheNewReport() throws Exception {
        String location = submit(body(pharmacyId, null, "INCORRECT_PHARMACY_INFORMATION", DESCRIPTION))
                .andReturn().getResponse().getHeader("Location");
        UUID id = jdbc.queryForObject("select id from report", UUID.class);

        assertThat(location).isEqualTo("/api/v1/reports/" + id);
    }

    @Test
    void acceptsAReportWithoutAMedicine() throws Exception {
        submit(body(pharmacyId, null, "INCORRECT_PHARMACY_INFORMATION", DESCRIPTION))
                .andExpect(status().isCreated());
        submit("{\"pharmacyId\":\"" + pharmacyId + "\",\"reportType\":\"INCORRECT_AVAILABILITY\",\"description\":\""
                + DESCRIPTION + "\"}")
                .andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("select count(*) from report where medicine_id is null", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void trimsTheDescriptionBeforeStoringIt() throws Exception {
        submit(body(pharmacyId, null, "INCORRECT_PHARMACY_INFORMATION", "   " + DESCRIPTION + "  "))
                .andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("select description from report", String.class)).isEqualTo(DESCRIPTION);
    }

    @Test
    void neverChangesPharmacyOrAvailabilityData() throws Exception {
        Instant confirmed = Instant.parse("2026-12-10T08:00:00Z");
        data.listed(pharmacyId, medicineId, "AVAILABLE", confirmed);

        submit(body(pharmacyId, medicineId, "INCORRECT_AVAILABILITY", DESCRIPTION)).andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("select status from availability", String.class)).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject(
                        "select last_confirmed_at = ? from availability", Boolean.class,
                        java.sql.Timestamp.from(confirmed)))
                .isTrue();
        assertThat(jdbc.queryForObject("select status from pharmacy", String.class)).isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("select version from pharmacy", Long.class)).isZero();
    }

    @Test
    void acceptsADescriptionOfExactlyTenAndOneThousandCharacters() throws Exception {
        submit(body(pharmacyId, null, "INCORRECT_PHARMACY_INFORMATION", "x".repeat(10)))
                .andExpect(status().isCreated());
        submit(body(pharmacyId, null, "INCORRECT_PHARMACY_INFORMATION", "x".repeat(1000)))
                .andExpect(status().isCreated());
    }

    // ---- not found ------------------------------------------------------------------------

    @Test
    void answersNotFoundForAnUnknownPharmacy() throws Exception {
        submit(body(UUID.randomUUID(), null, "INCORRECT_PHARMACY_INFORMATION", DESCRIPTION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"));
    }

    @Test
    void answersNotFoundForAPharmacyThatIsNotApproved() throws Exception {
        for (String state : new String[] {"PENDING", "REJECTED", "SUSPENDED"}) {
            UUID hidden = data.pharmacy(state + " Pharmacy", locality, state);

            submit(body(hidden, null, "INCORRECT_PHARMACY_INFORMATION", DESCRIPTION))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"));
        }
        assertThat(jdbc.queryForObject("select count(*) from report", Integer.class)).isZero();
    }

    @Test
    void answersNotFoundForAnUnknownOrInactiveMedicine() throws Exception {
        UUID withdrawn = data.medicine("Withdrawn Syrup", null, null, null, false);

        submit(body(pharmacyId, UUID.randomUUID(), "INCORRECT_AVAILABILITY", DESCRIPTION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDICINE_NOT_FOUND"));
        submit(body(pharmacyId, withdrawn, "INCORRECT_AVAILABILITY", DESCRIPTION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDICINE_NOT_FOUND"));
    }

    // ---- validation -----------------------------------------------------------------------

    @Test
    void rejectsAMissingPharmacyOrType() throws Exception {
        submit("{\"reportType\":\"INCORRECT_AVAILABILITY\",\"description\":\"" + DESCRIPTION + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("pharmacyId"));
        submit("{\"pharmacyId\":\"" + pharmacyId + "\",\"description\":\"" + DESCRIPTION + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reportType"));
    }

    @Test
    void rejectsADescriptionThatIsTooShortTooLongOrBlank() throws Exception {
        for (String description : new String[] {"too short", "   padded   ", " ".repeat(40), "", "x".repeat(1001)}) {
            submit(body(pharmacyId, null, "INCORRECT_PHARMACY_INFORMATION", description))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("description"));
        }
        assertThat(jdbc.queryForObject("select count(*) from report", Integer.class)).isZero();
    }

    @Test
    void rejectsAnUnknownReportTypeAndMalformedInput() throws Exception {
        submit(body(pharmacyId, null, "SOMETHING_ELSE", DESCRIPTION))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        submit("{\"pharmacyId\":\"not-a-uuid\",\"reportType\":\"INCORRECT_AVAILABILITY\",\"description\":\""
                + DESCRIPTION + "\"}")
                .andExpect(status().isBadRequest());
        submit("{\"pharmacyId\":").andExpect(status().isBadRequest());
        submit("").andExpect(status().isBadRequest());
    }

    @Test
    void ignoresFieldsTheCallerShouldNotSet() throws Exception {
        submit("{\"pharmacyId\":\"" + pharmacyId + "\",\"reportType\":\"INCORRECT_PHARMACY_INFORMATION\","
                + "\"description\":\"" + DESCRIPTION + "\",\"status\":\"RESOLVED\",\"resolvedBy\":1}")
                .andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("select status from report", String.class)).isEqualTo("OPEN");
    }

    @Test
    void requiresAJsonBody() throws Exception {
        mockMvc.perform(post("/api/v1/reports").contentType(MediaType.TEXT_PLAIN).content(DESCRIPTION))
                .andExpect(status().isUnsupportedMediaType());
    }

    // The service saves through JPA inside the test transaction; flush so plain SQL can see the row.
    private ResultActions submit(String json) throws Exception {
        ResultActions result = mockMvc.perform(
                post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content(json));
        entityManager.flush();
        return result;
    }

    private static String body(UUID pharmacy, UUID medicine, String type, String description) {
        return "{\"pharmacyId\":\"" + pharmacy + "\","
                + (medicine == null ? "" : "\"medicineId\":\"" + medicine + "\",")
                + "\"reportType\":\"" + type + "\",\"description\":\"" + description + "\"}";
    }
}
