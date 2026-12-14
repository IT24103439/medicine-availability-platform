package lk.medicineavailability.platform.web;

import java.util.ArrayList;
import java.util.List;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps every failure to an RFC 9457 Problem Details response ({@code application/problem+json})
 * with a stable {@code code}. Nothing from the exception itself (message, stack trace, SQL, class
 * names) reaches the client for unexpected errors; those are logged with the request id instead.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    static final String CONFLICT = "CONFLICT";
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    static final String BAD_REQUEST = "BAD_REQUEST";
    static final String NOT_FOUND = "NOT_FOUND";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** One invalid field in a request, returned in the {@code errors} list. */
    public record FieldViolation(String field, String message) {
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, exception.getCode(), exception.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail handleForbidden(ForbiddenException exception) {
        return problem(HttpStatus.FORBIDDEN, exception.getCode(), exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException exception) {
        return problem(HttpStatus.CONFLICT, exception.getCode(), exception.getMessage());
    }

    /**
     * A database constraint stopped the write, typically because two identical requests raced. The
     * constraint name and SQL stay in the server, not in the response.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataConflict() {
        return problem(HttpStatus.CONFLICT, CONFLICT, "The request conflicts with existing data.");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleConcurrentUpdate() {
        return problem(
                HttpStatus.CONFLICT,
                CONCURRENT_UPDATE,
                "The record was changed by someone else. Reload it and try again.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception) {
        log.error("Unhandled exception", exception);
        return internalError();
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<FieldViolation> violations = fieldViolations(exception.getBindingResult().getFieldErrors());
        return validationFailure(exception.getBody(), violations, exception, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<FieldViolation> violations = new ArrayList<>();
        exception.getParameterValidationResults().forEach(result -> {
            if (result instanceof ParameterErrors errors) {
                violations.addAll(fieldViolations(errors.getFieldErrors()));
            } else {
                String name = result.getMethodParameter().getParameterName();
                result.getResolvableErrors()
                        .forEach(error -> violations.add(new FieldViolation(name, messageOf(error.getDefaultMessage()))));
            }
        });
        return validationFailure(exception.getBody(), violations, exception, headers, status, request);
    }

    /**
     * Gives every framework-level failure (malformed JSON, wrong method, unsupported media type,
     * unknown path and so on) the same body shape, with generic wording where the framework text
     * would echo what the caller sent.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        // The parent builds the Problem Details body when none was given, so adjust it afterwards.
        ResponseEntity<Object> response = super.handleExceptionInternal(exception, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem && !hasCode(problem)) {
            describeFrameworkFailure(problem, status);
        }
        if (status.is5xxServerError()) {
            log.error("Request failed", exception);
        }
        return response;
    }

    private ResponseEntity<Object> validationFailure(
            ProblemDetail problem,
            List<FieldViolation> violations,
            Exception exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        problem.setDetail("One or more fields are invalid.");
        problem.setProperty("code", VALIDATION_FAILED);
        problem.setProperty("errors", violations);
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    // ProblemDetail returns null, not an empty map, until a property has been set.
    private static boolean hasCode(ProblemDetail problem) {
        return problem.getProperties() != null && problem.getProperties().containsKey("code");
    }

    private static void describeFrameworkFailure(ProblemDetail problem, HttpStatusCode status) {
        if (status.is5xxServerError()) {
            problem.setDetail("An unexpected error occurred.");
            problem.setProperty("code", INTERNAL_ERROR);
        } else if (status.value() == HttpStatus.BAD_REQUEST.value()) {
            problem.setDetail("The request could not be understood.");
            problem.setProperty("code", BAD_REQUEST);
        } else if (status.value() == HttpStatus.NOT_FOUND.value()) {
            problem.setDetail("The requested resource does not exist.");
            problem.setProperty("code", NOT_FOUND);
        } else {
            HttpStatus known = HttpStatus.resolve(status.value());
            problem.setProperty("code", known == null ? "ERROR" : known.name());
        }
    }

    private static List<FieldViolation> fieldViolations(List<FieldError> errors) {
        return errors.stream()
                .map(error -> new FieldViolation(error.getField(), messageOf(error.getDefaultMessage())))
                .toList();
    }

    private static String messageOf(String message) {
        return message == null ? "is invalid" : message;
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }

    private static ProblemDetail internalError() {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR, "An unexpected error occurred.");
    }
}
