package lk.medicineavailability.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class AudienceValidatorTest {

    private final AudienceValidator validator = new AudienceValidator("medicine-api");

    @Test
    void acceptsATokenWhoseAudienceListContainsTheExpectedValue() {
        assertThat(validator.validate(jwtWithAudience(List.of("other", "medicine-api"))).hasErrors()).isFalse();
    }

    @Test
    void acceptsASingleMatchingAudience() {
        assertThat(validator.validate(jwtWithAudience(List.of("medicine-api"))).hasErrors()).isFalse();
    }

    @Test
    void rejectsATokenIssuedForAnotherAudience() {
        assertThat(validator.validate(jwtWithAudience(List.of("another-api"))).hasErrors()).isTrue();
    }

    @Test
    void rejectsATokenWithoutAnAudience() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("s")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();

        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void doesNotMatchAPartOfTheAudience() {
        assertThat(validator.validate(jwtWithAudience(List.of("medicine-api-staging"))).hasErrors()).isTrue();
    }

    private static Jwt jwtWithAudience(List<String> audience) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject("s").audience(audience)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
    }
}
