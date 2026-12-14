package lk.medicineavailability.platform;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Application settings, bound from the {@code app.*} properties or the matching environment
 * variables. Required values have no default, so the application fails at startup without them.
 *
 * @param availabilityFreshness how long a pharmacy's confirmation stays valid before it shows as unknown
 * @param cors the browser origin allowed to call the API
 * @param rateLimit how many requests one client may make to the public endpoints
 * @param security how sign-in tokens are validated, and who the first administrator is
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("72h") @NotNull Duration availabilityFreshness,
        @Valid @NotNull Cors cors,
        @DefaultValue @Valid RateLimit rateLimit,
        @Valid @NotNull Security security) {

    /**
     * Where sign-in tokens come from. The backend validates the signature (against the key set at
     * {@code jwksUri}), the issuer, the audience and the expiry, and accepts nothing else.
     *
     * @param issuer the exact {@code iss} value of the tokens
     * @param audience a value that the {@code aud} claim must contain
     * @param jwksUri where the provider publishes its signing keys
     * @param firstAdministratorSubject the token {@code sub} of the first administrator, created at
     *     startup; leave empty once administrators exist
     */
    public record Security(
            @NotBlank String issuer,
            @NotBlank String audience,
            @NotBlank @Pattern(regexp = "https?://\\S+", message = "must be an http or https address") String jwksUri,
            @Pattern(regexp = "(\\S{1,255})?", message = "must be a single value of up to 255 characters")
                    String firstAdministratorSubject) {
    }

    /**
     * Limits are per client address and per minute.
     *
     * @param readPerMinute search and pharmacy page requests
     * @param reportPerMinute report submissions, kept low because they write data
     * @param clientIpHeader the header in which the hosting proxy appends the real client address, for
     *     example {@code X-Forwarded-For}; leave empty to use the connection address. Set it only
     *     when every request really passes through one such proxy, or callers could choose their own
     *     address.
     */
    public record RateLimit(
            @DefaultValue("60") @Min(1) int readPerMinute,
            @DefaultValue("5") @Min(1) int reportPerMinute,
            @Pattern(regexp = "[A-Za-z0-9-]{0,50}", message = "must be a header name") String clientIpHeader) {
    }

    /**
     * @param allowedOrigin the one frontend origin, for example {@code https://app.example.org}:
     *     scheme and host with an optional port, no path, no trailing slash, no wildcard
     */
    public record Cors(
            @NotBlank @Pattern(regexp = "https?://[A-Za-z0-9.-]+(:[0-9]{1,5})?",
                    message = "must be an origin such as https://example.org, without a path or wildcard")
            String allowedOrigin) {
    }
}
