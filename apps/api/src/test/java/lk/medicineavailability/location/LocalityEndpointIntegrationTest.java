package lk.medicineavailability.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import lk.medicineavailability.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The public list of towns that a pharmacy can be registered in, including the starter data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class LocalityEndpointIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void listsTheTownsOfADistrictWithoutASignIn() throws Exception {
        mockMvc.perform(get("/api/v1/localities").param("district", "Kandy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.name == 'Kandy')].districtName").value(hasItem("Kandy")))
                .andExpect(jsonPath("$.content[?(@.name == 'Gampola')]").exists())
                .andExpect(jsonPath("$.content[0].id").isNumber())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50));
    }

    @Test
    void listsTownsInAlphabeticalOrder() throws Exception {
        String names = mockMvc.perform(get("/api/v1/localities").param("district", "Colombo"))
                .andReturn().getResponse().getContentAsString();

        var parsed = new com.fasterxml.jackson.databind.ObjectMapper().readTree(names).get("content");
        var sorted = new java.util.ArrayList<String>();
        parsed.forEach(item -> sorted.add(item.get("name").asText()));
        assertThat(sorted).hasSizeGreaterThan(3).isSorted();
    }

    @Test
    void ignoresLetterCaseInTheDistrictName() throws Exception {
        mockMvc.perform(get("/api/v1/localities").param("district", "nuwara ELIYA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.name == 'Hatton')]").exists());
    }

    @Test
    void doesNotMixInTownsOfOtherDistricts() throws Exception {
        mockMvc.perform(get("/api/v1/localities").param("district", "Kandy"))
                .andExpect(jsonPath("$.content[*].name").value(not(hasItem("Colombo"))))
                .andExpect(jsonPath("$.content[*].districtName").value(not(hasItem("Colombo"))));
    }

    @Test
    void answersAnEmptyListForAnUnknownDistrict() throws Exception {
        mockMvc.perform(get("/api/v1/localities").param("district", "Atlantis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void startsWithAtLeastOneTownInEveryDistrict() {
        Integer districtsWithoutTowns = jdbc.queryForObject(
                "select count(*) from district d where not exists (select 1 from locality l where l.district_id = d.id)",
                Integer.class);

        assertThat(districtsWithoutTowns).isZero();
    }

    @Test
    void requiresAReasonableDistrictParameter() throws Exception {
        mockMvc.perform(get("/api/v1/localities")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/localities").param("district", "  ")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/localities").param("district", "x".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void limitsThePageSize() throws Exception {
        mockMvc.perform(get("/api/v1/localities").param("district", "Kandy").param("size", "101"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/localities").param("district", "Kandy").param("size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/localities").param("district", "Kandy").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/localities").param("district", "Kandy").param("size", "2"))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalPages").value(org.hamcrest.Matchers.greaterThan(1)));
    }
}
