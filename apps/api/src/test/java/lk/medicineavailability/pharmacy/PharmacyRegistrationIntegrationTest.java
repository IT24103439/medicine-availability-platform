package lk.medicineavailability.pharmacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Registration and "my pharmacy" through the real security chain and PostgreSQL. The caller's role
 * always comes from the database; the tests give the token only a subject, as the real converter does.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PharmacyRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private Long locality;

    @BeforeEach
    void seed() {
        locality = new PublicTestData(jdbc, Instant.now()).locality("Kandy", "Peradeniya");
    }

    private static RequestPostProcessor signedInAs(String subject) {
        return jwt().jwt(token -> token.subject(subject));
    }

    private String body(String name, Object localityId, String address, String phone) {
        return "{\"name\":" + quote(name) + ",\"localityId\":" + localityId + ",\"address\":" + quote(address)
                + ",\"phone\":" + quote(phone) + "}";
    }

    private static String quote(String value) {
        return value == null ? "null" : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private String validBody() {
        return body("Hillside Chemists", locality, "12 Temple Road, Peradeniya", "0812345678");
    }

    private ResultActions register(String subject, String json) throws Exception {
        ResultActions result = mockMvc.perform(post("/api/v1/pharmacies")
                .with(signedInAs(subject))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
        // The test transaction never commits, so write pending changes before reading rows by SQL.
        entityManager.flush();
        return result;
    }

    private Long userId(String subject) {
        return jdbc.queryForObject("select id from app_user where subject = ?", Long.class, subject);
    }

    private long pharmacyCount() {
        return jdbc.queryForObject("select count(*) from pharmacy where name = 'Hillside Chemists'", Long.class);
    }

    // Authentication

    @Test
    void rejectsRegistrationWithoutAToken() throws Exception {
        mockMvc.perform(post("/api/v1/pharmacies").contentType(MediaType.APPLICATION_JSON).content(validBody()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        assertThat(pharmacyCount()).isZero();
    }

    @Test
    void rejectsMyPharmacyWithoutAToken() throws Exception {
        mockMvc.perform(get("/api/v1/me/pharmacy"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    // Registration

    @Test
    void registersAPendingPharmacyForANewSubject() throws Exception {
        register("person-1", validBody())
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/me/pharmacy"))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("Hillside Chemists"))
                .andExpect(jsonPath("$.localityId").value(locality))
                .andExpect(jsonPath("$.localityName").value("Peradeniya"))
                .andExpect(jsonPath("$.districtName").value("Kandy"))
                .andExpect(jsonPath("$.address").value("12 Temple Road, Peradeniya"))
                .andExpect(jsonPath("$.phone").value("0812345678"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());

        Map<String, Object> row = jdbc.queryForMap("select * from pharmacy");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("registered_by")).isEqualTo(userId("person-1"));
        assertThat(jdbc.queryForObject("select role from app_user where subject = 'person-1'", String.class))
                .isEqualTo("PHARMACY_STAFF");
        assertThat(jdbc.queryForObject(
                        "select pharmacy_id from pharmacy_staff where user_id = ?", UUID.class, userId("person-1")))
                .isEqualTo(row.get("id"));
    }

    @Test
    void storesTrimmedTextAndNoPhoneWhenItIsBlank() throws Exception {
        register("person-1", body("  Hillside Chemists  ", locality, "  12 Temple Road  ", "  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").doesNotExist());

        Map<String, Object> row = jdbc.queryForMap("select * from pharmacy");
        assertThat(row.get("name")).isEqualTo("Hillside Chemists");
        assertThat(row.get("address")).isEqualTo("12 Temple Road");
        assertThat(row.get("phone")).isNull();
    }

    @Test
    void ignoresStatusAndOwnerSentByTheClient() throws Exception {
        String json = "{\"name\":\"Hillside Chemists\",\"localityId\":" + locality
                + ",\"address\":\"12 Temple Road\",\"status\":\"APPROVED\",\"registeredBy\":1,\"reviewedBy\":1}";

        register("person-1", json).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));

        Map<String, Object> row = jdbc.queryForMap("select * from pharmacy");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("registered_by")).isEqualTo(userId("person-1"));
        assertThat(row.get("reviewed_by")).isNull();
    }

    @Test
    void doesNotShowAPendingPharmacyToThePublic() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());
        UUID id = jdbc.queryForObject("select id from pharmacy", UUID.class);

        mockMvc.perform(get("/api/v1/pharmacies/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void trustsTheDatabaseRoleAndNotARoleInTheToken() throws Exception {
        mockMvc.perform(post("/api/v1/pharmacies")
                        .with(jwt().jwt(token -> token.subject("person-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody()))
                .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("select role from app_user where subject = 'person-1'", String.class))
                .isEqualTo("PHARMACY_STAFF");
    }

    @Test
    void refusesASecondPharmacyForTheSamePerson() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());

        register("person-1", validBody())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHARMACY_ALREADY_REGISTERED"));
        assertThat(pharmacyCount()).isEqualTo(1);
    }

    @Test
    void refusesAnAdministrator() throws Exception {
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");

        register("admin-1", validBody())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(pharmacyCount()).isZero();
    }

    @Test
    void answersNotFoundForAnUnknownLocalityAndCreatesNothing() throws Exception {
        register("person-1", body("Hillside Chemists", 999999, "12 Temple Road", null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LOCALITY_NOT_FOUND"));
        assertThat(pharmacyCount()).isZero();
    }

    // Validation

    @Test
    void rejectsInvalidFieldsAndNamesThem() throws Exception {
        String longName = "n".repeat(151);
        String longAddress = "a".repeat(256);
        String[][] cases = {
            {body(null, locality, "12 Temple Road", null), "name"},
            {body("   ", locality, "12 Temple Road", null), "name"},
            {body("X", locality, "12 Temple Road", null), "name"},
            {body(longName, locality, "12 Temple Road", null), "name"},
            {body("Hillside", null, "12 Temple Road", null), "localityId"},
            {body("Hillside", -1, "12 Temple Road", null), "localityId"},
            {body("Hillside", "\"abc\"", "12 Temple Road", null), "localityId"},
            {body("Hillside", locality, null, null), "address"},
            {body("Hillside", locality, "  ", null), "address"},
            {body("Hillside", locality, longAddress, null), "address"},
            {body("Hillside", locality, "12 Temple Road", "call me"), "phone"},
            {body("Hillside", locality, "12 Temple Road", "123"), "phone"},
            {body("Hillside", locality, "12 Temple Road", "+".repeat(25)), "phone"},
        };
        for (String[] testCase : cases) {
            ResultActions result = register("person-1", testCase[0]).andExpect(status().isBadRequest());
            if (!testCase[0].contains("\"abc\"")) {
                result.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                        .andExpect(jsonPath("$.errors[?(@.field == '" + testCase[1] + "')]").exists());
            }
        }
        assertThat(jdbc.queryForObject("select count(*) from pharmacy", Integer.class)).isZero();
    }

    @Test
    void acceptsAPhoneWithCountryCodeAndSpaces() throws Exception {
        register("person-1", body("Hillside Chemists", locality, "12 Temple Road", "+94 81 234 5678"))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        register("person-1", "{not json").andExpect(status().isBadRequest());
    }

    // My pharmacy

    @Test
    void answersNotFoundWhenThePersonHasNoPharmacy() throws Exception {
        mockMvc.perform(get("/api/v1/me/pharmacy").with(signedInAs("person-1")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_REGISTERED"));
    }

    @Test
    void showsThePersonTheirOwnPharmacyWithItsStatus() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/me/pharmacy").with(signedInAs("person-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Hillside Chemists"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    void neverShowsAnotherPersonsPharmacy() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/me/pharmacy").with(signedInAs("person-2")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/me/pharmacy").with(signedInAs("person-1"))).andExpect(status().isOk());
    }

    @Test
    void showsTheReasonWhenAnAdministratorRejectedThePharmacy() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");
        jdbc.update(
                "update pharmacy set status = 'REJECTED', rejection_reason = 'Licence not shown', "
                        + "reviewed_by = ?, reviewed_at = now()",
                userId("admin-1"));
        // The update went around JPA, so drop the cached entity to read the new row.
        entityManager.clear();

        mockMvc.perform(get("/api/v1/me/pharmacy").with(signedInAs("person-1")))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Licence not shown"));
    }

    // Editing and resubmitting

    private ResultActions edit(String subject, String json) throws Exception {
        ResultActions result = mockMvc.perform(put("/api/v1/me/pharmacy")
                .with(signedInAs(subject))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private String changedBody() {
        return body("  Hillside Pharmacy  ", locality, " 14 Temple Road ", "0771234567");
    }

    private void decide(String status, String reason) {
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN') on conflict do nothing");
        jdbc.update(
                "update pharmacy set status = ?, rejection_reason = ?, reviewed_by = (select id from app_user where subject = 'admin-1'),"
                        + " reviewed_at = now()",
                status, reason);
        entityManager.clear();
    }

    @Test
    void resubmitsARejectedPharmacyForReviewWithTheCorrectedDetails() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());
        decide("REJECTED", "Address incomplete");

        edit("person-1", changedBody())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.name").value("Hillside Pharmacy"))
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());

        Map<String, Object> row = jdbc.queryForMap("select * from pharmacy");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("address")).isEqualTo("14 Temple Road");
        assertThat(row.get("phone")).isEqualTo("0771234567");
        assertThat(row.get("rejection_reason")).isNull();
        assertThat(row.get("reviewed_by")).isNull();
        assertThat(row.get("reviewed_at")).isNull();
    }

    @Test
    void letsAPendingRegistrationBeCorrectedWhileItWaits() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());

        edit("person-1", changedBody()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        assertThat(jdbc.queryForObject("select name from pharmacy", String.class)).isEqualTo("Hillside Pharmacy");
    }

    @Test
    void doesNotLetAnApprovedOrSuspendedPharmacyBeChangedThisWay() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());
        for (String status : new String[] {"APPROVED", "SUSPENDED"}) {
            decide(status, null);
            edit("person-1", changedBody())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PHARMACY_NOT_EDITABLE"));
            assertThat(jdbc.queryForObject("select name from pharmacy", String.class)).isEqualTo("Hillside Chemists");
            assertThat(jdbc.queryForObject("select status from pharmacy", String.class)).isEqualTo(status);
        }
    }

    @Test
    void refusesToEditWithoutAPharmacyOrAToken() throws Exception {
        edit("person-1", changedBody())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_REGISTERED"));
        mockMvc.perform(put("/api/v1/me/pharmacy").contentType(MediaType.APPLICATION_JSON).content(changedBody()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refusesAnAdministratorAndNeverTouchesAnotherPersonsPharmacy() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");

        edit("admin-1", changedBody()).andExpect(status().isForbidden());
        edit("person-2", changedBody()).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select name from pharmacy", String.class)).isEqualTo("Hillside Chemists");
    }

    @Test
    void validatesAnEditLikeARegistration() throws Exception {
        register("person-1", validBody()).andExpect(status().isCreated());
        edit("person-1", body("X", locality, "12 Temple Road", null)).andExpect(status().isBadRequest());
        edit("person-1", body("Hillside", 999999, "12 Temple Road", null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LOCALITY_NOT_FOUND"));
        assertThat(jdbc.queryForObject("select name from pharmacy", String.class)).isEqualTo("Hillside Chemists");
    }
}
