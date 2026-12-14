package lk.medicineavailability.platform.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Answers a missing or invalid token with a 401 Problem Details body. The reason a token was
 * refused is not given to the caller, so the response does not help someone forge one.
 */
@Component
class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ProblemResponseWriter writer;

    ProblemAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.writer = new ProblemResponseWriter(objectMapper);
    }

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        boolean tokenWasSent = exception instanceof OAuth2AuthenticationException;
        response.setHeader("WWW-Authenticate", tokenWasSent ? "Bearer error=\"invalid_token\"" : "Bearer");
        writer.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required.");
    }
}
