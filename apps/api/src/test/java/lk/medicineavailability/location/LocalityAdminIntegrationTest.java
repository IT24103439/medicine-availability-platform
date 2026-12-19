package lk.medicineavailability.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.time.Instant;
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
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Administrator maintenance of localities. The role is read from the database, not from the token. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class LocalityAdminIntegrationTest {

    private static final String BASE = "/api/v1/admin/localities";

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
        ResultActions result = mockMvc.perform(request.with(jwt().jwt(token -> token.subject(subject))));
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private static String body(String district, String name) {
        return "{\"districtName\":\"" + district + "\",\"name\":\"" + name + "\"}";
    }

    private int count(String name) {
        return jdbc.queryForObject("select count(*) from locality where name = ?", Integer.class, name);
    }

    // Authentication and role

    @Test
    void refusesEveryEndpointWithoutAToken() throws Exception {
        Long id = data.locality("Kandy", "Teldeniya");
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body("Kandy", "Pilimatalawa")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(count("Pilimatalawa")).isZero();
        assertThat(count("Teldeniya")).isEqualTo(1);
    }

    @Test
    void refusesPharmacyStaffAndStrangersWithForbidden() throws Exception {
        Long id = data.locality("Kandy", "Teldeniya");
        for (String subject : new String[] {"staff-subject", "nobody-knows-me"}) {
            act("GET", BASE, subject, null).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            act("POST", BASE, subject, body("Kandy", "Pilimatalawa")).andExpect(status().isForbidden());
            act("PUT", BASE + "/" + id, subject, "{\"name\":\"Renamed\"}").andExpect(status().isForbidden());
        }
        assertThat(count("Pilimatalawa")).isZero();
        assertThat(count("Renamed")).isZero();
    }

    @Test
    void ignoresAnAdministratorRoleThatOnlyTheTokenClaims() throws Exception {
        mockMvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Kandy", "Pilimatalawa"))
                        .with(jwt().jwt(token -> token.subject("staff-subject"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
        assertThat(count("Pilimatalawa")).isZero();
    }

    // Listing

    @Test
    void listsLocalitiesOfOneDistrictAlphabetically() throws Exception {
        data.locality("Mannar", "Zeta Town");
        data.locality("Mannar", "Alpha Town");
        act("GET", BASE + "?district=Mannar", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Alpha Town", "Mannar", "Zeta Town")))
                .andExpect(jsonPath("$.content[0].districtName").value("Mannar"))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void listsEveryLocalityWhenNoDistrictIsGiven() throws Exception {
        int stored = jdbc.queryForObject("select count(*) from locality", Integer.class);
        act("GET", BASE + "?size=1", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(stored));
    }

    @Test
    void rejectsAnOversizedPage() throws Exception {
        act("GET", BASE + "?size=51", "admin-1", null).andExpect(status().isBadRequest());
    }

    // Adding

    @Test
    void addsALocalityAndReturnsItWithALocation() throws Exception {
        act("POST", BASE, "admin-1", body("Kandy", "  Pilimatalawa "))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith(BASE + "/")))
                .andExpect(jsonPath("$.name").value("Pilimatalawa"))
                .andExpect(jsonPath("$.districtName").value("Kandy"));
        assertThat(count("Pilimatalawa")).isEqualTo(1);
    }

    @Test
    void ignoresLetterCaseInTheDistrictName() throws Exception {
        act("POST", BASE, "admin-1", body("kandy", "Pilimatalawa"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.districtName").value("Kandy"));
    }

    @Test
    void refusesAnUnknownDistrict() throws Exception {
        act("POST", BASE, "admin-1", body("Atlantis", "Pilimatalawa"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DISTRICT_NOT_FOUND"));
        assertThat(count("Pilimatalawa")).isZero();
    }

    @Test
    void refusesADuplicateNameInTheSameDistrictIgnoringCase() throws Exception {
        data.locality("Kandy", "Teldeniya");
        act("POST", BASE, "admin-1", body("Kandy", "TELDENIYA"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOCALITY_ALREADY_EXISTS"));
    }

    @Test
    void allowsTheSameNameInAnotherDistrict() throws Exception {
        data.locality("Kandy", "Teldeniya");
        act("POST", BASE, "admin-1", body("Matale", "Teldeniya")).andExpect(status().isCreated());
    }

    @Test
    void rejectsBlankMissingAndTooLongValues() throws Exception {
        act("POST", BASE, "admin-1", body("Kandy", "   ")).andExpect(status().isBadRequest());
        act("POST", BASE, "admin-1", "{\"districtName\":\"Kandy\"}").andExpect(status().isBadRequest());
        act("POST", BASE, "admin-1", "{\"name\":\"Pilimatalawa\"}").andExpect(status().isBadRequest());
        act("POST", BASE, "admin-1", body("Kandy", "x".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // Renaming

    @Test
    void renamesALocalityAndKeepsItsPharmacies() throws Exception {
        Long id = data.locality("Kandy", "Teldeniya");
        var pharmacy = data.pharmacy("City Pharmacy", id, "APPROVED");
        act("PUT", BASE + "/" + id, "admin-1", "{\"name\":\" Teldeniya Town \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Teldeniya Town"))
                .andExpect(jsonPath("$.districtName").value("Kandy"));
        assertThat(jdbc.queryForObject("select locality_id from pharmacy where id = ?", Long.class, pharmacy))
                .isEqualTo(id);
    }

    @Test
    void allowsChangingOnlyTheLetterCaseOfOwnName() throws Exception {
        Long id = data.locality("Kandy", "teldeniya");
        act("PUT", BASE + "/" + id, "admin-1", "{\"name\":\"Teldeniya\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Teldeniya"));
    }

    @Test
    void refusesARenameThatCollidesWithAnotherLocality() throws Exception {
        data.locality("Kandy", "Teldeniya");
        Long other = data.locality("Kandy", "Pilimatalawa");
        act("PUT", BASE + "/" + other, "admin-1", "{\"name\":\"teldeniya\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOCALITY_ALREADY_EXISTS"));
        assertThat(count("Pilimatalawa")).isEqualTo(1);
    }

    @Test
    void refusesToRenameAnUnknownLocality() throws Exception {
        act("PUT", BASE + "/999999", "admin-1", "{\"name\":\"Anything\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LOCALITY_NOT_FOUND"));
    }

    @Test
    void rejectsABlankNewName() throws Exception {
        Long id = data.locality("Kandy", "Teldeniya");
        act("PUT", BASE + "/" + id, "admin-1", "{\"name\":\"  \"}").andExpect(status().isBadRequest());
        assertThat(count("Teldeniya")).isEqualTo(1);
    }
}
