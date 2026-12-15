package lk.medicineavailability.identity;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The frontend asks who is signed in so it can show the right links; the backend still decides access. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class CurrentUserEndpointIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static RequestPostProcessor as(String subject) {
        return jwt().jwt(token -> token.subject(subject));
    }

    @Test
    void rejectsARequestWithoutAToken() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void reportsTheRoleStoredInTheDatabase() throws Exception {
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN'), ('staff-1', 'PHARMACY_STAFF')");

        mockMvc.perform(get("/api/v1/me").with(as("admin-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(get("/api/v1/me").with(as("staff-1")))
                .andExpect(jsonPath("$.role").value("PHARMACY_STAFF"));
    }

    @Test
    void reportsNoRoleForAPersonWhoHasNotRegistered() throws Exception {
        mockMvc.perform(get("/api/v1/me").with(as("newcomer")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").doesNotExist())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void ignoresARoleThatOnlyTheTokenClaims() throws Exception {
        mockMvc.perform(get("/api/v1/me")
                        .with(jwt().jwt(token -> token.subject("newcomer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(jsonPath("$.role").doesNotExist());
    }

    @Test
    void doesNotCreateAUserJustByAsking() throws Exception {
        mockMvc.perform(get("/api/v1/me").with(as("newcomer"))).andExpect(status().isOk());

        org.assertj.core.api.Assertions.assertThat(
                        jdbc.queryForObject("select count(*) from app_user where subject = 'newcomer'", Integer.class))
                .isZero();
    }
}
