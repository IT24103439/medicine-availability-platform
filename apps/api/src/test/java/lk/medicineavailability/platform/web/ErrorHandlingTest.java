package lk.medicineavailability.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = ErrorHandlingTest.ProbeController.class)
@Import({ErrorHandlingTest.ProbeController.class, WebSecurityConfiguration.class, WebTestClockConfiguration.class,
    PermitAllSecurityTestConfiguration.class})
@ExtendWith(OutputCaptureExtension.class)
class ErrorHandlingTest {

    private static final String PROBLEM_JSON = "application/problem+json";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void reportsEveryInvalidFieldWithAStableCode() throws Exception {
        mockMvc.perform(post("/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\" \",\"note\":\"" + "x".repeat(11) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'name')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'note')]").exists());
    }

    @Test
    void reportsAnInvalidQueryParameterByName() throws Exception {
        mockMvc.perform(get("/probe/page").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("page"));
    }

    @Test
    void answersMalformedJsonWithoutEchoingTheParserMessage() throws Exception {
        mockMvc.perform(post("/probe/validate").contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.detail").value("The request could not be understood."));
    }

    @Test
    void answersANonNumericParameterWithoutEchoingIt() throws Exception {
        mockMvc.perform(get("/probe/page").param("page", "<script>"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("script"))));
    }

    @Test
    void mapsANotFoundExceptionToItsOwnCode() throws Exception {
        mockMvc.perform(get("/probe/missing"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("PHARMACY_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Pharmacy not found."));
    }

    @Test
    void answersAnUnknownPathWithAGenericNotFound() throws Exception {
        mockMvc.perform(get("/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("The requested resource does not exist."));
    }

    @Test
    void answersAWrongMethodWithMethodNotAllowed() throws Exception {
        mockMvc.perform(post("/probe/missing"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void mapsAForbiddenExceptionToItsOwnStatus() throws Exception {
        mockMvc.perform(get("/probe/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void mapsAConflictExceptionToItsOwnCode() throws Exception {
        mockMvc.perform(get("/probe/already-there"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHARMACY_ALREADY_REGISTERED"));
    }

    @Test
    void mapsABrokenDatabaseConstraintToAConflictWithoutRevealingIt() throws Exception {
        mockMvc.perform(get("/probe/constraint"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("pharmacy_staff_pk"))));
    }

    @Test
    void mapsAnOptimisticLockFailureToAConflict() throws Exception {
        mockMvc.perform(get("/probe/conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test
    void hidesTheDetailsOfAnUnexpectedErrorAndLogsThemWithTheRequestId(CapturedOutput output) throws Exception {
        String requestId = "req-unexpected-1";

        mockMvc.perform(get("/probe/boom").header("X-Request-Id", requestId))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("select"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ProbeController"))));

        assertThat(output.getOut())
                .contains("Unhandled exception")
                .contains("select secret from internal_table")
                .contains(requestId);
    }

    @Test
    void generatesARequestIdWhenNoneIsSupplied() throws Exception {
        String requestId = mockMvc.perform(get("/probe/request-id"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andReturn()
                .getResponse()
                .getHeader("X-Request-Id");

        assertThat(requestId).matches("[0-9a-f-]{36}");
    }

    @Test
    void reusesASafeRequestIdFromTheCaller() throws Exception {
        mockMvc.perform(get("/probe/request-id").header("X-Request-Id", "edge-trace-12345"))
                .andExpect(header().string("X-Request-Id", "edge-trace-12345"))
                .andExpect(content().string("edge-trace-12345"));
    }

    @Test
    void replacesAnUnsafeRequestIdFromTheCaller() throws Exception {
        String requestId = mockMvc.perform(get("/probe/request-id").header("X-Request-Id", "bad id\" injected"))
                .andReturn()
                .getResponse()
                .getHeader("X-Request-Id");

        assertThat(requestId).doesNotContain(" ").matches("[0-9a-f-]{36}");
    }

    @Test
    void clearsTheLoggingContextAfterTheRequest() throws Exception {
        mockMvc.perform(get("/probe/request-id"));

        assertThat(MDC.get("requestId")).isNull();
    }

    record ProbeRequest(@NotBlank String name, @Size(max = 10) String note) {
    }

    @RestController
    static class ProbeController {

        @PostMapping("/probe/validate")
        String validate(@Valid @RequestBody ProbeRequest request) {
            return request.name();
        }

        @GetMapping("/probe/page")
        String page(@RequestParam @Min(0) int page) {
            return String.valueOf(page);
        }

        @GetMapping("/probe/missing")
        String missing() {
            throw new NotFoundException("PHARMACY_NOT_FOUND", "Pharmacy not found.");
        }

        @GetMapping("/probe/conflict")
        String conflict() {
            throw new OptimisticLockingFailureException("stale pharmacy row");
        }

        @GetMapping("/probe/forbidden")
        String forbidden() {
            throw new ForbiddenException("FORBIDDEN", "You may not do this.");
        }

        @GetMapping("/probe/already-there")
        String alreadyThere() {
            throw new ConflictException("PHARMACY_ALREADY_REGISTERED", "Already registered.");
        }

        @GetMapping("/probe/constraint")
        String constraint() {
            throw new DataIntegrityViolationException("duplicate key value violates constraint pharmacy_staff_pk");
        }

        @GetMapping("/probe/boom")
        String boom() {
            throw new IllegalStateException("select secret from internal_table");
        }

        @GetMapping("/probe/request-id")
        String requestId() {
            return MDC.get("requestId");
        }
    }
}
