package lk.medicineavailability.platform.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The deployment sits behind one proxy that appends the real client address to a header. */
@WebMvcTest(controllers = RateLimitClientAddressTest.ProbeController.class)
@Import({
    RateLimitClientAddressTest.ProbeController.class,
    RateLimitClientAddressTest.ClockConfiguration.class,
    PermitAllSecurityTestConfiguration.class,
    WebSecurityConfiguration.class
})
@TestPropertySource(properties = {
    "app.rate-limit.read-per-minute=2",
    "app.rate-limit.client-ip-header=X-Forwarded-For"
})
class RateLimitClientAddressTest {

    @TestConfiguration
    static class ClockConfiguration {
        @Bean
        Clock clock() {
            return new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void countsByTheLastAddressTheProxyAppended() throws Exception {
        // The proxy is the same for everyone, so only the header tells clients apart.
        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "203.0.113.5"));
        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "203.0.113.5"));

        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "203.0.113.5"))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "203.0.113.6"))
                .andExpect(status().isOk());
    }

    @Test
    void doesNotLetACallerEscapeTheLimitByInventingEarlierAddresses() throws Exception {
        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "1.1.1.1, 198.51.100.7"));
        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "2.2.2.2, 198.51.100.7"));

        mockMvc.perform(get("/api/v1/search").with(proxy()).header("X-Forwarded-For", "3.3.3.3, 198.51.100.7"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void fallsBackToTheConnectionAddressWhenTheHeaderIsMissingOrMalformed() throws Exception {
        mockMvc.perform(get("/api/v1/search").with(from("10.1.1.1")));
        mockMvc.perform(get("/api/v1/search").with(from("10.1.1.1")).header("X-Forwarded-For", "<script>"));

        mockMvc.perform(get("/api/v1/search").with(from("10.1.1.1")).header("X-Forwarded-For", ""))
                .andExpect(status().isTooManyRequests());
    }

    private static RequestPostProcessor proxy() {
        return from("10.9.9.9");
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    @RestController
    static class ProbeController {

        @GetMapping("/api/v1/search")
        String read() {
            return "ok";
        }
    }
}
