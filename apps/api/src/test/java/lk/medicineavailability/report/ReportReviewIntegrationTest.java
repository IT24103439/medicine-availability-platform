package lk.medicineavailability.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Administrator review of reports through the real security chain and PostgreSQL. The role is read
 * from the database; the tests give each token only a subject.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, ReportReviewIntegrationTest.FixedClock.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class ReportReviewIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
    private static final String BASE = "/api/v1/admin/reports";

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
    private UUID pharmacy;
    private UUID panadol;
    private Long adminId;

    @BeforeEach
    void seed() {
        data = new PublicTestData(jdbc, NOW);
        pharmacy = data.pharmacy("Hillside Chemists", data.locality("Kandy", "Peradeniya"), "APPROVED");
        panadol = data.medicine("Panadol", "Paracetamol", "500 mg", "Tablet", true);
        adminId = jdbc.queryForObject("insert into app_user (subject, role) values ('admin-1', 'ADMIN') returning id", Long.class);
    }

    private UUID report(String type, UUID medicine, String description, Instant createdAt) {
        return jdbc.queryForObject(
                "insert into report (pharmacy_id, medicine_id, report_type, description, created_at)"
                        + " values (?, ?, ?, ?, ?) returning id",
                UUID.class, pharmacy, medicine, type, description, Timestamp.from(createdAt));
    }

    private UUID openReport() {
        return report("INCORRECT_AVAILABILITY", panadol, "Listed as available but the shelf was empty.", NOW.minus(Duration.ofHours(3)));
    }

    private static RequestPostProcessor as(String subject) {
        return jwt().jwt(token -> token.subject(subject));
    }

    private ResultActions act(String method, String path, String subject) throws Exception {
        MockHttpServletRequestBuilder request = method.equals("GET") ? get(path) : post(path);
        ResultActions result = mockMvc.perform(request.with(as(subject)));
        // Pending changes are written so that rows can be read by SQL, and the cache is dropped so later reads see them.
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("select * from report where id = ?", id);
    }

    // Authentication and role

    @Test
    void refusesEveryEndpointWithoutAToken() throws Exception {
        UUID id = openReport();
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        for (String action : new String[] {"resolve", "dismiss"}) {
            mockMvc.perform(post(BASE + "/" + id + "/" + action))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
        assertThat(row(id).get("status")).isEqualTo("OPEN");
    }

    @Test
    void refusesPharmacyStaffAndStrangersWithForbidden() throws Exception {
        UUID id = openReport();
        for (String subject : new String[] {"staff-subject", "nobody-knows-me"}) {
            act("GET", BASE, subject).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            act("POST", BASE + "/" + id + "/resolve", subject).andExpect(status().isForbidden());
            act("POST", BASE + "/" + id + "/dismiss", subject).andExpect(status().isForbidden());
        }
        assertThat(row(id).get("status")).isEqualTo("OPEN");
    }

    @Test
    void doesNotLetStaffCloseAReportAboutTheirOwnPharmacy() throws Exception {
        UUID id = openReport();
        jdbc.update("insert into pharmacy_staff (user_id, pharmacy_id) values ((select id from app_user where subject = 'staff-subject'), ?)", pharmacy);

        act("POST", BASE + "/" + id + "/dismiss", "staff-subject").andExpect(status().isForbidden());
        assertThat(row(id).get("status")).isEqualTo("OPEN");
    }

    @Test
    void ignoresAnAdministratorRoleThatOnlyTheTokenClaims() throws Exception {
        UUID id = openReport();
        mockMvc.perform(post(BASE + "/" + id + "/resolve")
                        .with(jwt().jwt(token -> token.subject("staff-subject"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
        assertThat(row(id).get("status")).isEqualTo("OPEN");
    }

    // List

    @Test
    void listsReportsOldestFirstWithPharmacyAndMedicineNames() throws Exception {
        report("INCORRECT_PHARMACY_INFORMATION", null, "The phone number on the page is wrong.", NOW.minus(Duration.ofHours(30)));
        openReport();

        act("GET", BASE, "admin-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].reportType").value("INCORRECT_PHARMACY_INFORMATION"))
                .andExpect(jsonPath("$.content[0].pharmacyId").value(pharmacy.toString()))
                .andExpect(jsonPath("$.content[0].pharmacyName").value("Hillside Chemists"))
                .andExpect(jsonPath("$.content[0].medicineId").doesNotExist())
                .andExpect(jsonPath("$.content[0].medicineName").doesNotExist())
                .andExpect(jsonPath("$.content[0].description").value("The phone number on the page is wrong."))
                .andExpect(jsonPath("$.content[0].status").value("OPEN"))
                .andExpect(jsonPath("$.content[1].medicineName").value("Panadol"))
                .andExpect(jsonPath("$.content[1].strength").value("500 mg"));
    }

    @Test
    void showsNothingThatIdentifiesTheReporter() throws Exception {
        openReport();

        String body = act("GET", BASE, "admin-1").andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("reporter", "reportedBy", "subject", "email");
    }

    @Test
    void filtersByStatus() throws Exception {
        UUID open = openReport();
        UUID done = report("INCORRECT_AVAILABILITY", panadol, "Was out of stock all day yesterday.", NOW.minus(Duration.ofHours(1)));
        jdbc.update("update report set status = 'RESOLVED', resolved_by = ?, resolved_at = ? where id = ?", adminId, Timestamp.from(NOW), done);

        act("GET", BASE + "?status=OPEN", "admin-1").andExpect(jsonPath("$.content[*].id", contains(open.toString())));
        act("GET", BASE + "?status=RESOLVED", "admin-1")
                .andExpect(jsonPath("$.content[*].id", contains(done.toString())))
                .andExpect(jsonPath("$.content[0].resolvedAt").value("2026-12-12T10:00:00Z"));
        act("GET", BASE + "?status=DISMISSED", "admin-1").andExpect(jsonPath("$.totalElements").value(0));
        act("GET", BASE, "admin-1").andExpect(jsonPath("$.totalElements").value(2));
        act("GET", BASE + "?status=NONSENSE", "admin-1").andExpect(status().isBadRequest());
    }

    @Test
    void pagesTheListAndCapsThePageSize() throws Exception {
        for (int hours = 1; hours <= 5; hours++) {
            report("INCORRECT_AVAILABILITY", panadol, "Report number " + hours + " about the shelf.", NOW.minus(Duration.ofHours(10 - hours)));
        }

        act("GET", BASE + "?size=2&page=1", "admin-1")
                .andExpect(jsonPath("$.content[*].description", contains("Report number 3 about the shelf.", "Report number 4 about the shelf.")))
                .andExpect(jsonPath("$.totalPages").value(3));
        act("GET", BASE + "?size=51", "admin-1").andExpect(status().isBadRequest());
        act("GET", BASE + "?size=0", "admin-1").andExpect(status().isBadRequest());
    }

    // Resolve and dismiss

    @Test
    void resolvesAReportAndRecordsWhoAndWhen() throws Exception {
        UUID id = openReport();

        act("POST", BASE + "/" + id + "/resolve", "admin-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").value("2026-12-12T10:00:00Z"));

        Map<String, Object> saved = row(id);
        assertThat(saved.get("status")).isEqualTo("RESOLVED");
        assertThat(saved.get("resolved_by")).isEqualTo(adminId);
        assertThat(((Timestamp) saved.get("resolved_at")).toInstant()).isEqualTo(NOW);
    }

    @Test
    void dismissesAReport() throws Exception {
        UUID id = openReport();

        act("POST", BASE + "/" + id + "/dismiss", "admin-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"));
        assertThat(row(id).get("status")).isEqualTo("DISMISSED");
        assertThat(row(id).get("resolved_by")).isEqualTo(adminId);
    }

    @Test
    void neverChangesThePharmacyOrItsAvailability() throws Exception {
        UUID id = openReport();
        data.listed(pharmacy, panadol, "AVAILABLE", NOW.minus(Duration.ofHours(1)));

        act("POST", BASE + "/" + id + "/resolve", "admin-1").andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select status from pharmacy where id = ?", String.class, pharmacy)).isEqualTo("APPROVED");
        Map<String, Object> listing = jdbc.queryForMap("select * from availability where pharmacy_id = ? and medicine_id = ?", pharmacy, panadol);
        assertThat(listing.get("status")).isEqualTo("AVAILABLE");
        assertThat(((Timestamp) listing.get("last_confirmed_at")).toInstant()).isEqualTo(NOW.minus(Duration.ofHours(1)));
    }

    @Test
    void doesNotReopenOrSwitchAClosedReport() throws Exception {
        UUID id = openReport();
        act("POST", BASE + "/" + id + "/resolve", "admin-1").andExpect(status().isOk());

        for (String action : new String[] {"resolve", "dismiss"}) {
            act("POST", BASE + "/" + id + "/" + action, "admin-1")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("REPORT_ALREADY_CLOSED"));
        }
        assertThat(row(id).get("status")).isEqualTo("RESOLVED");
    }

    @Test
    void reportsAnUnknownReport() throws Exception {
        for (String action : new String[] {"resolve", "dismiss"}) {
            act("POST", BASE + "/" + UUID.randomUUID() + "/" + action, "admin-1")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("REPORT_NOT_FOUND"));
        }
    }
}
