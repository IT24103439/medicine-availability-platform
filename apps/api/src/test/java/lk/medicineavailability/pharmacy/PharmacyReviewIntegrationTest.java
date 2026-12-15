package lk.medicineavailability.pharmacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Administrator review of pharmacies through the real security chain and PostgreSQL. The role is
 * read from the database; the tests give each token only a subject.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PharmacyReviewIntegrationTest {

    private static final String BASE = "/api/v1/admin/pharmacies";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private PublicTestData data;
    private Long locality;
    private Long adminId;

    @BeforeEach
    void seed() {
        data = new PublicTestData(jdbc, Instant.now());
        locality = data.locality("Kandy", "Peradeniya");
        adminId = jdbc.queryForObject(
                "insert into app_user (subject, role) values ('admin-1', 'ADMIN') returning id", Long.class);
    }

    private static RequestPostProcessor as(String subject) {
        return jwt().jwt(token -> token.subject(subject));
    }

    private ResultActions act(String method, String path, String subject, String json) throws Exception {
        var request = method.equals("GET") ? get(path) : post(path).contentType(MediaType.APPLICATION_JSON);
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
        return jdbc.queryForMap("select * from pharmacy where id = ?", id);
    }

    private UUID pending() {
        return data.pharmacy("Hillside Chemists", locality, "PENDING");
    }

    // Authentication and role

    @Test
    void refusesEveryEndpointWithoutAToken() throws Exception {
        UUID id = pending();
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        for (String action : new String[] {"approve", "reject", "suspend"}) {
            mockMvc.perform(post(BASE + "/" + id + "/" + action).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
        assertThat(row(id).get("status")).isEqualTo("PENDING");
    }

    @Test
    void refusesPharmacyStaffAndStrangersWithForbidden() throws Exception {
        UUID id = pending();
        for (String subject : new String[] {"staff-subject", "nobody-knows-me"}) {
            act("GET", BASE, subject, null).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            act("POST", BASE + "/" + id + "/approve", subject, null).andExpect(status().isForbidden());
            act("POST", BASE + "/" + id + "/reject", subject, "{\"reason\":\"No licence\"}").andExpect(status().isForbidden());
            act("POST", BASE + "/" + id + "/suspend", subject, null).andExpect(status().isForbidden());
        }
        assertThat(row(id).get("status")).isEqualTo("PENDING");
    }

    @Test
    void doesNotLetStaffApproveTheirOwnPharmacy() throws Exception {
        UUID id = pending();
        jdbc.update("insert into pharmacy_staff (user_id, pharmacy_id) values ((select id from app_user where subject = 'staff-subject'), ?)", id);

        act("POST", BASE + "/" + id + "/approve", "staff-subject", null).andExpect(status().isForbidden());
        assertThat(row(id).get("status")).isEqualTo("PENDING");
    }

    @Test
    void ignoresAnAdministratorRoleThatOnlyTheTokenClaims() throws Exception {
        UUID id = pending();
        mockMvc.perform(post(BASE + "/" + id + "/approve")
                        .with(jwt().jwt(token -> token.subject("staff-subject"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
        assertThat(row(id).get("status")).isEqualTo("PENDING");
    }

    // Listing

    @Test
    void listsPharmaciesOldestFirstWithTheirTown() throws Exception {
        UUID newer = data.pharmacy("Newer Pharmacy", locality, "PENDING");
        UUID older = data.pharmacy("Older Pharmacy", locality, "PENDING");
        jdbc.update("update pharmacy set created_at = ? where id = ?", Timestamp.from(Instant.parse("2026-01-01T00:00:00Z")), older);
        jdbc.update("update pharmacy set created_at = ? where id = ?", Timestamp.from(Instant.parse("2026-02-01T00:00:00Z")), newer);

        act("GET", BASE, "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Older Pharmacy"))
                .andExpect(jsonPath("$.content[1].name").value("Newer Pharmacy"))
                .andExpect(jsonPath("$.content[0].localityName").value("Peradeniya"))
                .andExpect(jsonPath("$.content[0].districtName").value("Kandy"))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].address").value("72 Peradeniya Road"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void filtersByStatus() throws Exception {
        pending();
        data.pharmacy("Approved One", locality, "APPROVED");
        data.pharmacy("Rejected One", locality, "REJECTED");

        act("GET", BASE + "?status=PENDING", "admin-1", null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Hillside Chemists"));
        act("GET", BASE + "?status=REJECTED", "admin-1", null)
                .andExpect(jsonPath("$.content[0].rejectionReason").value("Incomplete details"));
        act("GET", BASE, "admin-1", null).andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void validatesTheListParameters() throws Exception {
        act("GET", BASE + "?status=DELETED", "admin-1", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?size=51", "admin-1", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?size=0", "admin-1", null).andExpect(status().isBadRequest());
        act("GET", BASE + "?page=-1", "admin-1", null).andExpect(status().isBadRequest());
    }

    // Decisions

    @Test
    void approvesAPendingPharmacyAndRecordsWhoAndWhen() throws Exception {
        UUID id = pending();

        act("POST", BASE + "/" + id + "/approve", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedAt").exists());

        Map<String, Object> saved = row(id);
        assertThat(saved.get("status")).isEqualTo("APPROVED");
        assertThat(saved.get("reviewed_by")).isEqualTo(adminId);
        assertThat(saved.get("reviewed_at")).isNotNull();
        assertThat(saved.get("rejection_reason")).isNull();
    }

    @Test
    void makesAnApprovedPharmacyPublicAndASuspendedOneHiddenAgain() throws Exception {
        UUID id = pending();
        mockMvc.perform(get("/api/v1/pharmacies/" + id)).andExpect(status().isNotFound());

        act("POST", BASE + "/" + id + "/approve", "admin-1", null).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/pharmacies/" + id)).andExpect(status().isOk());

        act("POST", BASE + "/" + id + "/suspend", "admin-1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(get("/api/v1/pharmacies/" + id)).andExpect(status().isNotFound());

        act("POST", BASE + "/" + id + "/approve", "admin-1", null).andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(get("/api/v1/pharmacies/" + id)).andExpect(status().isOk());
    }

    @Test
    void rejectsWithATrimmedReasonThatTheOwnerCanRead() throws Exception {
        UUID id = pending();

        act("POST", BASE + "/" + id + "/reject", "admin-1", "{\"reason\":\"  Licence number not shown  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Licence number not shown"));

        assertThat(row(id).get("rejection_reason")).isEqualTo("Licence number not shown");
        assertThat(row(id).get("reviewed_by")).isEqualTo(adminId);
    }

    @Test
    void showsTheOwnerTheDecisionOnTheirOwnEndpoint() throws Exception {
        UUID id = pending();
        jdbc.update("insert into pharmacy_staff (user_id, pharmacy_id) values ((select id from app_user where subject = 'staff-subject'), ?)", id);
        act("POST", BASE + "/" + id + "/reject", "admin-1", "{\"reason\":\"No licence\"}").andExpect(status().isOk());

        act("GET", "/api/v1/me/pharmacy", "staff-subject", null)
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("No licence"));
    }

    @Test
    void requiresAReasonOfReasonableLengthToReject() throws Exception {
        UUID id = pending();
        String[] bodies = {"{}", "{\"reason\":null}", "{\"reason\":\"   \"}", "{\"reason\":\"ab\"}",
            "{\"reason\":\"" + "r".repeat(501) + "\"}"};
        for (String body : bodies) {
            act("POST", BASE + "/" + id + "/reject", "admin-1", body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        act("POST", BASE + "/" + id + "/reject", "admin-1", null).andExpect(status().isBadRequest());
        assertThat(row(id).get("status")).isEqualTo("PENDING");
    }

    @Test
    void clearsTheRejectionReasonWhenAnAppealIsUpheld() throws Exception {
        UUID id = data.pharmacy("Rejected One", locality, "REJECTED");

        act("POST", BASE + "/" + id + "/approve", "admin-1", null).andExpect(status().isOk());

        assertThat(row(id).get("status")).isEqualTo("APPROVED");
        assertThat(row(id).get("rejection_reason")).isNull();
    }

    @Test
    void refusesDecisionsThatTheLifecycleDoesNotAllow() throws Exception {
        UUID pendingId = pending();
        UUID approvedId = data.pharmacy("Approved One", locality, "APPROVED");
        UUID rejectedId = data.pharmacy("Rejected One", locality, "REJECTED");

        act("POST", BASE + "/" + approvedId + "/approve", "admin-1", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        act("POST", BASE + "/" + approvedId + "/reject", "admin-1", "{\"reason\":\"Changed my mind\"}")
                .andExpect(status().isConflict());
        act("POST", BASE + "/" + pendingId + "/suspend", "admin-1", null).andExpect(status().isConflict());
        act("POST", BASE + "/" + rejectedId + "/reject", "admin-1", "{\"reason\":\"Again\"}").andExpect(status().isConflict());
        act("POST", BASE + "/" + rejectedId + "/suspend", "admin-1", null).andExpect(status().isConflict());

        assertThat(row(pendingId).get("status")).isEqualTo("PENDING");
        assertThat(row(approvedId).get("status")).isEqualTo("APPROVED");
        assertThat(row(rejectedId).get("status")).isEqualTo("REJECTED");
    }

    @Test
    void answersNotFoundForAnUnknownPharmacyAndBadRequestForAMalformedId() throws Exception {
        act("POST", BASE + "/" + UUID.randomUUID() + "/approve", "admin-1", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"));
        act("POST", BASE + "/not-a-uuid/approve", "admin-1", null).andExpect(status().isBadRequest());
    }
}
