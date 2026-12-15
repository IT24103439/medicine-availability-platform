package lk.medicineavailability.catalog;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The list of medicines that pharmacy staff choose from: active entries only. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class MedicinePickerIntegrationTest {

    private static final String BASE = "/api/v1/medicines";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private PublicTestData data;

    @BeforeEach
    void seed() {
        data = new PublicTestData(jdbc, Instant.now());
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");
    }

    private ResultActions fetch(String path, String subject) throws Exception {
        return mockMvc.perform(get(path).with(jwt().jwt(token -> token.subject(subject))));
    }

    @Test
    void refusesARequestWithoutAToken() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
    }

    @Test
    void refusesAdministratorsAndStrangers() throws Exception {
        for (String subject : new String[] {"admin-1", "nobody-knows-me"}) {
            fetch(BASE, subject).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Test
    void listsActiveMedicinesByName() throws Exception {
        data.medicine("zinc sulphate", null, "20 mg", "Tablet", true);
        data.medicine("Amoxicillin", "Amoxicillin", "250 mg", "Capsule", true);
        data.medicine("Old brand", null, null, null, false);

        fetch(BASE, "staff-subject")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].name", contains("Amoxicillin", "zinc sulphate")))
                .andExpect(jsonPath("$.content[0].id").exists());
    }

    @Test
    void searchesNameAndGenericNameAndTreatsWildcardsAsText() throws Exception {
        data.medicine("Panadol", "Paracetamol", "500 mg", "Tablet", true);
        data.medicine("Brufen", "Ibuprofen", "400 mg", "Tablet", true);
        data.medicine("Retired paracetamol", "Paracetamol", null, null, false);

        fetch(BASE + "?query=PARACET", "staff-subject").andExpect(jsonPath("$.content[*].name", contains("Panadol")));
        fetch(BASE + "?query=brufe", "staff-subject").andExpect(jsonPath("$.content[*].name", contains("Brufen")));
        fetch(BASE + "?query=%25", "staff-subject").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void pagesTheListAndCapsThePageSize() throws Exception {
        for (int i = 1; i <= 3; i++) {
            data.medicine("Medicine " + i, null, null, null, true);
        }

        fetch(BASE + "?size=2&page=1", "staff-subject")
                .andExpect(jsonPath("$.content[*].name", contains("Medicine 3")))
                .andExpect(jsonPath("$.totalPages").value(2));
        fetch(BASE + "?size=51", "staff-subject").andExpect(status().isBadRequest());
        fetch(BASE + "?size=0", "staff-subject").andExpect(status().isBadRequest());
    }
}
