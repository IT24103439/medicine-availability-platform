package lk.medicineavailability.platform;

import jakarta.validation.Valid;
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
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("72h") @NotNull Duration availabilityFreshness,
        @Valid @NotNull Cors cors) {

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
