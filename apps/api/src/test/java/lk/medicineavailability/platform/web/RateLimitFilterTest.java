package lk.medicineavailability.platform.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = RateLimitFilterTest.ProbeController.class)
@Import({
    RateLimitFilterTest.ProbeController.class,
    RateLimitFilterTest.ClockConfiguration.class,
    PermitAllSecurityTestConfiguration.class,
    WebSecurityConfiguration.class
})
@TestPropertySource(properties = {"app.rate-limit.read-per-minute=3", "app.rate-limit.report-per-minute=2"})
class RateLimitFilterTest {

    static final MutableClock CLOCK = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));

    @TestConfiguration
    static class ClockConfiguration {
        @Bean
        Clock clock() {
            return CLOCK;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void answersTooManyRequestsAfterTheReadLimit() throws Exception {
        String path = "/api/v1/search";
        RequestPostProcessor client = from("10.0.0.1");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get(path).with(client)).andExpect(status().isOk());
        }

        mockMvc.perform(get(path).with(client))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Too many requests.")))
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void sharesOneReadBudgetBetweenSearchPharmacyPagesAndLocalities() throws Exception {
        RequestPostProcessor client = from("10.0.0.2");
        mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/pharmacies/abc").with(client)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/localities").with(client)).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isTooManyRequests());
    }

    @Test
    void limitsReportSubmissionSeparatelyAndMoreStrictly() throws Exception {
        RequestPostProcessor client = from("10.0.0.3");
        mockMvc.perform(post("/api/v1/reports").with(client)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/reports").with(client)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/reports").with(client)).andExpect(status().isTooManyRequests());

        // Reading is a different budget and is still available.
        mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isOk());
    }

    @Test
    void countsEachClientAddressOnItsOwn() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/v1/search").with(from("10.0.0.4")));
        }

        mockMvc.perform(get("/api/v1/search").with(from("10.0.0.4"))).andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/api/v1/search").with(from("10.0.0.5"))).andExpect(status().isOk());
    }

    @Test
    void ignoresAForwardedHeaderUnlessTheDeploymentTrustsOne() throws Exception {
        // Without a configured header, a caller cannot pick its own bucket by sending one.
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/v1/search").with(from("10.0.0.6")).header("X-Forwarded-For", "1.1.1." + i));
        }

        mockMvc.perform(get("/api/v1/search").with(from("10.0.0.6")).header("X-Forwarded-For", "9.9.9.9"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void allowsRequestsAgainWhenTheWindowEnds() throws Exception {
        RequestPostProcessor client = from("10.0.0.7");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/v1/search").with(client));
        }
        mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isTooManyRequests());

        CLOCK.advance(Duration.ofMinutes(1));

        mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isOk());
    }

    @Test
    void cannotBeAvoidedWithPathParametersInTheUrl() throws Exception {
        RequestPostProcessor client = from("10.0.0.9");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v1/search;jsessionid=1").with(client)).andExpect(status().isTooManyRequests());
    }

    @Test
    void leavesOtherPathsAndPreflightRequestsAlone() throws Exception {
        RequestPostProcessor client = from("10.0.0.8");
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(get("/api/v1/other").with(client)).andExpect(status().isOk());
            mockMvc.perform(options("/api/v1/search")
                    .header("Origin", "http://localhost:5173")
                    .header("Access-Control-Request-Method", "GET")
                    .with(client)).andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v1/search").with(client)).andExpect(status().isOk());
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    @RestController
    static class ProbeController {

        @GetMapping({"/api/v1/search", "/api/v1/localities", "/api/v1/pharmacies/abc", "/api/v1/pharmacies/abc/availability",
            "/api/v1/other"})
        String read() {
            return "ok";
        }

        @PostMapping("/api/v1/reports")
        String report() {
            return "ok";
        }
    }
}
