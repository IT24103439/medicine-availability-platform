package lk.medicineavailability.platform.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import lk.medicineavailability.platform.AppProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Limits the public endpoints per client address: reading (search and pharmacy pages) and report
 * submission have separate budgets. It runs after the CORS and security header filters so that a
 * 429 response carries the same headers as any other.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 3)
class RateLimitFilter extends OncePerRequestFilter {

    private static final Pattern ADDRESS = Pattern.compile("[0-9A-Fa-f:.]{3,45}");
    private static final String SEARCH_PATH = "/api/v1/search";
    private static final String PHARMACY_PATH_PREFIX = "/api/v1/pharmacies/";
    private static final String REPORT_PATH = "/api/v1/reports";

    private enum Budget { READ, REPORT }

    private final RateLimiter limiter;
    private final AppProperties.RateLimit settings;
    private final ObjectMapper objectMapper;

    RateLimitFilter(Clock clock, AppProperties properties, ObjectMapper objectMapper) {
        this.limiter = new RateLimiter(clock, Duration.ofMinutes(1));
        this.settings = properties.rateLimit();
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return budgetFor(request) == null;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Budget budget = budgetFor(request);
        int limit = budget == Budget.REPORT ? settings.reportPerMinute() : settings.readPerMinute();
        RateLimiter.Decision decision = limiter.tryAcquire(budget + ":" + clientAddress(request), limit);
        if (decision.allowed()) {
            chain.doFilter(request, response);
        } else {
            reject(response, decision.retryAfterSeconds());
        }
    }

    // The path is normalised the way Spring MVC does it, so ";x=1" or encoded segments cannot skip the limit.
    private static Budget budgetFor(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        String method = request.getMethod();
        if ("GET".equals(method) && (path.equals(SEARCH_PATH) || path.startsWith(PHARMACY_PATH_PREFIX))) {
            return Budget.READ;
        }
        if ("POST".equals(method) && path.equals(REPORT_PATH)) {
            return Budget.REPORT;
        }
        return null;
    }

    // The last value of the configured header is the one the trusted proxy added. Earlier values
    // come from the caller and can be anything.
    private String clientAddress(HttpServletRequest request) {
        String headerName = settings.clientIpHeader();
        if (headerName != null && !headerName.isBlank()) {
            List<String> lines = Collections.list(request.getHeaders(headerName));
            if (!lines.isEmpty()) {
                String line = lines.get(lines.size() - 1);
                String candidate = line.substring(line.lastIndexOf(',') + 1).trim();
                if (ADDRESS.matcher(candidate).matches()) {
                    return candidate;
                }
            }
        }
        return request.getRemoteAddr();
    }

    private void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Try again in " + retryAfterSeconds + " seconds.");
        problem.setProperty("code", "RATE_LIMITED");
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
