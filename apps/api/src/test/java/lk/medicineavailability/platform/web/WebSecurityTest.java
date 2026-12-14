package lk.medicineavailability.platform.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = WebSecurityTest.ProbeController.class)
@Import({WebSecurityTest.ProbeController.class, WebSecurityConfiguration.class, WebTestClockConfiguration.class,
    PermitAllSecurityTestConfiguration.class})
class WebSecurityTest {

    private static final String ALLOWED = "http://localhost:5173";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void allowsTheConfiguredOrigin() throws Exception {
        mockMvc.perform(get("/api/v1/probe").header("Origin", ALLOWED))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
                .andExpect(header().string("Access-Control-Expose-Headers", "X-Request-Id, Location"));
    }

    @Test
    void refusesAnotherOrigin() throws Exception {
        mockMvc.perform(get("/api/v1/probe").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void answersAPreflightFromTheConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/probe")
                        .header("Origin", ALLOWED)
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED))
                .andExpect(header().string("Access-Control-Max-Age", "3600"));
    }

    @Test
    void refusesAPreflightFromAnotherOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/probe")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesARequestHeaderThatIsNotListed() throws Exception {
        mockMvc.perform(options("/api/v1/probe")
                        .header("Origin", ALLOWED)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "x-custom"))
                .andExpect(status().isForbidden());
    }

    @Test
    void addsSecurityHeadersToASuccessfulResponse() throws Exception {
        mockMvc.perform(get("/api/v1/probe"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000"));
    }

    @Test
    void addsSecurityHeadersToAnErrorResponse() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @RestController
    static class ProbeController {

        @GetMapping("/api/v1/probe")
        String probe() {
            return "ok";
        }
    }
}
