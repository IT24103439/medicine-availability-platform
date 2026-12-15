package lk.medicineavailability.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Administrator maintenance of the medicine catalogue through the real security chain and
 * PostgreSQL. The role is read from the database; the tests give each token only a subject.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class MedicineCatalogAdminIntegrationTest {

    private static final String BASE = "/api/v1/admin/medicines";
    private static final String PARACETAMOL =
            "{\"name\":\"Panadol\",\"genericName\":\"Paracetamol\",\"strength\":\"500 mg\",\"dosageForm\":\"Tablet\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private PublicTestData data;

    @BeforeEach
    void seed() {
        data = new PublicTestData(jdbc, Instant.now());
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");
    }

    private static RequestPostProcessor as(String subject) {
        return jwt().jwt(token -> token.subject(subject));
    }

    private ResultActions act(String method, String path, String subject, String json) throws Exception {
        MockHttpServletRequestBuilder request =
                switch (method) {
                    case "GET" -> get(path);
                    case "PUT" -> put(path).contentType(MediaType.APPLICATION_JSON);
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

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("select * from medicine where id = ?", id);
    }

    private int medicineCount() {
        return jdbc.queryForObject("select count(*) from medicine", Integer.class);
    }

    private UUID existing() {
        return data.medicine("Panadol", "Paracetamol", "500 mg", "Tablet", true);
    }

    // Authentication and role

    @Test
    void refusesEveryEndpointWithoutAToken() throws Exception {
        UUID id = existing();
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(PARACETAMOL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON).content(PARACETAMOL))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + "/" + id + "/deactivate")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + "/" + id + "/activate")).andExpect(status().isUnauthorized());
        assertThat(medicineCount()).isEqualTo(1);
        assertThat(row(id).get("active")).isEqualTo(true);
    }

    @Test
    void refusesPharmacyStaffAndStrangersWithForbidden() throws Exception {
        UUID id = existing();
        for (String subject : new String[] {"staff-subject", "nobody-knows-me"}) {
            act("GET", BASE, subject, null).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            act("POST", BASE, subject, PARACETAMOL.replace("Panadol", "Other")).andExpect(status().isForbidden());
            act("PUT", BASE + "/" + id, subject, PARACETAMOL.replace("Panadol", "Renamed")).andExpect(status().isForbidden());
            act("POST", BASE + "/" + id + "/deactivate", subject, null).andExpect(status().isForbidden());
            act("POST", BASE + "/" + id + "/activate", subject, null).andExpect(status().isForbidden());
        }
        assertThat(medicineCount()).isEqualTo(1);
        assertThat(row(id).get("name")).isEqualTo("Panadol");
        assertThat(row(id).get("active")).isEqualTo(true);
    }

    @Test
    void ignoresAnAdministratorRoleThatOnlyTheTokenClaims() throws Exception {
        mockMvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARACETAMOL)
                        .with(jwt().jwt(token -> token.subject("staff-subject"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
        assertThat(medicineCount()).isZero();
    }

    // Create

    @Test
    void createsAMedicineAndReturnsItsLocation() throws Exception {
        String location = act("POST", BASE, "admin-1", PARACETAMOL)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Panadol"))
                .andExpect(jsonPath("$.genericName").value("Paracetamol"))
                .andExpect(jsonPath("$.strength").value("500 mg"))
                .andExpect(jsonPath("$.dosageForm").value("Tablet"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn()
                .getResponse()
                .getHeader("Location");

        UUID id = jdbc.queryForObject("select id from medicine where name = 'Panadol'", UUID.class);
        assertThat(location).isEqualTo(BASE + "/" + id);
        assertThat(row(id).get("active")).isEqualTo(true);
    }

    @Test
    void trimsTextAndStoresBlankOptionalFieldsAsNothing() throws Exception {
        act("POST", BASE, "admin-1", "{\"name\":\"  Amoxicillin  \",\"genericName\":\"   \",\"strength\":\"\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Amoxicillin"))
                .andExpect(jsonPath("$.genericName").doesNotExist())
                .andExpect(jsonPath("$.strength").doesNotExist())
                .andExpect(jsonPath("$.dosageForm").doesNotExist());

        Map<String, Object> saved = jdbc.queryForMap("select * from medicine where name = 'Amoxicillin'");
        assertThat(saved.get("generic_name")).isNull();
        assertThat(saved.get("strength")).isNull();
    }

    @Test
    void rejectsInvalidInputWithFieldErrors() throws Exception {
        String tooLong = "x".repeat(151);
        for (String body : new String[] {
            "{}",
            "{\"name\":\"   \"}",
            "{\"name\":\"" + tooLong + "\"}",
            "{\"name\":\"Ok\",\"genericName\":\"" + tooLong + "\"}",
            "{\"name\":\"Ok\",\"strength\":\"" + "x".repeat(51) + "\"}",
            "{\"name\":\"Ok\",\"dosageForm\":\"" + "x".repeat(51) + "\"}"
        }) {
            act("POST", BASE, "admin-1", body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        assertThat(medicineCount()).isZero();
    }

    @Test
    void refusesADuplicateIgnoringLetterCaseAndSpaces() throws Exception {
        existing();

        act("POST", BASE, "admin-1", "{\"name\":\" panadol \",\"strength\":\"500 MG\",\"dosageForm\":\"tablet\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEDICINE_ALREADY_EXISTS"));
        assertThat(medicineCount()).isEqualTo(1);
    }

    @Test
    void allowsTheSameNameWithADifferentStrengthOrForm() throws Exception {
        existing();

        act("POST", BASE, "admin-1", "{\"name\":\"Panadol\",\"strength\":\"1 g\",\"dosageForm\":\"Tablet\"}")
                .andExpect(status().isCreated());
        act("POST", BASE, "admin-1", "{\"name\":\"Panadol\",\"strength\":\"500 mg\",\"dosageForm\":\"Syrup\"}")
                .andExpect(status().isCreated());
        assertThat(medicineCount()).isEqualTo(3);
    }

    @Test
    void treatsTwoEntriesWithoutStrengthOrFormAsDuplicates() throws Exception {
        act("POST", BASE, "admin-1", "{\"name\":\"Oral rehydration salts\"}").andExpect(status().isCreated());

        act("POST", BASE, "admin-1", "{\"name\":\"oral rehydration salts\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEDICINE_ALREADY_EXISTS"));
    }

    // Update

    @Test
    void updatesAMedicine() throws Exception {
        UUID id = existing();

        act("PUT", BASE + "/" + id, "admin-1",
                        "{\"name\":\"Panadol Extra\",\"genericName\":\"Paracetamol\",\"strength\":\"500 mg\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Panadol Extra"))
                .andExpect(jsonPath("$.dosageForm").doesNotExist());

        Map<String, Object> saved = row(id);
        assertThat(saved.get("name")).isEqualTo("Panadol Extra");
        assertThat(saved.get("dosage_form")).isNull();
        assertThat(saved.get("active")).isEqualTo(true);
    }

    @Test
    void acceptsAnUpdateThatKeepsTheSameIdentity() throws Exception {
        UUID id = existing();

        act("PUT", BASE + "/" + id, "admin-1", PARACETAMOL.replace("Paracetamol", "Acetaminophen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genericName").value("Acetaminophen"));
    }

    @Test
    void refusesAnUpdateThatCollidesWithAnotherEntry() throws Exception {
        existing();
        UUID other = data.medicine("Panadol", null, "1 g", "Tablet", true);

        act("PUT", BASE + "/" + other, "admin-1", PARACETAMOL)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEDICINE_ALREADY_EXISTS"));
        assertThat(row(other).get("strength")).isEqualTo("1 g");
    }

    @Test
    void reportsAnUnknownMedicineOnUpdate() throws Exception {
        act("PUT", BASE + "/" + UUID.randomUUID(), "admin-1", PARACETAMOL)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDICINE_NOT_FOUND"));
    }

    // Deactivate and activate

    @Test
    void deactivatesAndReactivatesWithoutLosingPharmacyListings() throws Exception {
        UUID id = existing();
        UUID pharmacy = data.pharmacy("Hillside Chemists", data.locality("Kandy", "Peradeniya"), "APPROVED");
        data.listed(pharmacy, id, "AVAILABLE", Instant.now());

        act("POST", BASE + "/" + id + "/deactivate", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        assertThat(row(id).get("active")).isEqualTo(false);
        assertThat(jdbc.queryForObject("select count(*) from availability where medicine_id = ?", Integer.class, id))
                .isEqualTo(1);

        act("POST", BASE + "/" + id + "/activate", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        assertThat(row(id).get("active")).isEqualTo(true);
    }

    @Test
    void repeatingADeactivationIsHarmless() throws Exception {
        UUID id = data.medicine("Old brand", null, null, null, false);

        act("POST", BASE + "/" + id + "/deactivate", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void reportsAnUnknownMedicineOnDeactivateAndActivate() throws Exception {
        for (String action : new String[] {"deactivate", "activate"}) {
            act("POST", BASE + "/" + UUID.randomUUID() + "/" + action, "admin-1", null)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("MEDICINE_NOT_FOUND"));
        }
    }

    // List

    @Test
    void listsMedicinesByNameIgnoringLetterCase() throws Exception {
        data.medicine("zinc sulphate", null, "20 mg", "Tablet", true);
        data.medicine("Amoxicillin", "Amoxicillin", "250 mg", "Capsule", true);
        data.medicine("Brufen", "Ibuprofen", "400 mg", "Tablet", false);

        act("GET", BASE, "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].name", contains("Amoxicillin", "Brufen", "zinc sulphate")));
    }

    @Test
    void filtersByActiveState() throws Exception {
        data.medicine("Amoxicillin", null, null, null, true);
        data.medicine("Brufen", null, null, null, false);

        act("GET", BASE + "?active=true", "admin-1", null)
                .andExpect(jsonPath("$.content[*].name", contains("Amoxicillin")));
        act("GET", BASE + "?active=false", "admin-1", null)
                .andExpect(jsonPath("$.content[*].name", contains("Brufen")));
    }

    @Test
    void searchesNameAndGenericNameAndTreatsWildcardsAsText() throws Exception {
        data.medicine("Panadol", "Paracetamol", "500 mg", "Tablet", true);
        data.medicine("Brufen", "Ibuprofen", "400 mg", "Tablet", true);

        act("GET", BASE + "?query=PANA", "admin-1", null)
                .andExpect(jsonPath("$.content[*].name", contains("Panadol")));
        act("GET", BASE + "?query=ibupro", "admin-1", null)
                .andExpect(jsonPath("$.content[*].name", contains("Brufen")));
        act("GET", BASE + "?query=%25", "admin-1", null).andExpect(jsonPath("$.totalElements").value(0));
        act("GET", BASE + "?query=_", "admin-1", null).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void pagesTheListAndCapsThePageSize() throws Exception {
        for (int i = 1; i <= 5; i++) {
            data.medicine("Medicine " + i, null, null, null, true);
        }

        act("GET", BASE + "?size=2&page=1", "admin-1", null)
                .andExpect(jsonPath("$.content[*].name", contains("Medicine 3", "Medicine 4")))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
        act("GET", BASE + "?size=51", "admin-1", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?size=0", "admin-1", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?page=-1", "admin-1", null).andExpect(status().isBadRequest());
    }
}
