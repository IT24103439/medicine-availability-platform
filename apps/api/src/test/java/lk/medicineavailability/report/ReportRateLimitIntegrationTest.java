package lk.medicineavailability.report;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import lk.medicineavailability.PostgresTestConfiguration;
import lk.medicineavailability.PublicTestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Confirms the real report route is covered by the report rate limit. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = "app.rate-limit.report-per-minute=2")
@Transactional
class ReportRateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void limitsHowOftenOneClientCanSubmitReports() throws Exception {
        PublicTestData data = new PublicTestData(jdbc, Instant.now());
        UUID pharmacy = data.pharmacy("Hillside Chemists", data.locality("Kandy", "Peradeniya"), "APPROVED");
        String json = "{\"pharmacyId\":\"" + pharmacy
                + "\",\"reportType\":\"INCORRECT_PHARMACY_INFORMATION\",\"description\":\"The phone number is wrong.\"}";

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}
