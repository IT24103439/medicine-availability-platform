package lk.medicineavailability.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AppPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class, ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "app.security.issuer=https://issuer.example/token",
                    "app.security.audience=medicine-api",
                    "app.security.jwks-uri=https://issuer.example/jwks");

    @EnableConfigurationProperties(AppProperties.class)
    static class Config {
    }

    @Test
    void usesSeventyTwoHoursWhenNothingIsConfigured() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(AppProperties.class).availabilityFreshness())
                    .isEqualTo(Duration.ofHours(72));
        });
    }

    @Test
    void readsAConfiguredFreshnessLimit() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org", "app.availability-freshness=24h")
                .run(context -> assertThat(context.getBean(AppProperties.class).availabilityFreshness())
                        .isEqualTo(Duration.ofHours(24)));
    }

    @Test
    void failsToStartWithoutAnAllowedOrigin() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsAWildcardOrigin() {
        runner.withPropertyValues("app.cors.allowed-origin=*").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsAnOriginWithATrailingSlashOrPath() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org/")
                .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org/search")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void acceptsALocalOriginWithAPort() {
        runner.withPropertyValues("app.cors.allowed-origin=http://localhost:5173")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void usesTheDefaultRateLimitsWhenNothingIsConfigured() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org").run(context -> {
            AppProperties.RateLimit limits = context.getBean(AppProperties.class).rateLimit();
            assertThat(limits.readPerMinute()).isEqualTo(60);
            assertThat(limits.reportPerMinute()).isEqualTo(5);
            assertThat(limits.clientIpHeader()).isNull();
        });
    }

    @Test
    void readsConfiguredRateLimits() {
        runner.withPropertyValues(
                        "app.cors.allowed-origin=https://app.example.org",
                        "app.rate-limit.read-per-minute=120",
                        "app.rate-limit.report-per-minute=2",
                        "app.rate-limit.client-ip-header=X-Forwarded-For")
                .run(context -> {
                    AppProperties.RateLimit limits = context.getBean(AppProperties.class).rateLimit();
                    assertThat(limits.readPerMinute()).isEqualTo(120);
                    assertThat(limits.reportPerMinute()).isEqualTo(2);
                    assertThat(limits.clientIpHeader()).isEqualTo("X-Forwarded-For");
                });
    }

    @Test
    void rejectsALimitBelowOneAndAMalformedHeaderName() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org", "app.rate-limit.read-per-minute=0")
                .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org", "app.rate-limit.client-ip-header=bad header")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void readsTheTokenSettings() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org").run(context -> {
            AppProperties.Security security = context.getBean(AppProperties.class).security();
            assertThat(security.issuer()).isEqualTo("https://issuer.example/token");
            assertThat(security.audience()).isEqualTo("medicine-api");
            assertThat(security.jwksUri()).isEqualTo("https://issuer.example/jwks");
            assertThat(security.firstAdministratorSubject()).isNull();
        });
    }

    @Test
    void failsToStartWithoutTheTokenSettings() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ConfigurationPropertiesAutoConfiguration.class, ValidationAutoConfiguration.class))
                .withUserConfiguration(Config.class)
                .withPropertyValues("app.cors.allowed-origin=https://app.example.org")
                .run(context -> assertThat(context).hasFailed());
        for (String missing : new String[] {"issuer", "audience", "jwks-uri"}) {
            runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org", "app.security." + missing + "=")
                    .run(context -> assertThat(context).hasFailed());
        }
    }

    @Test
    void rejectsAJwksAddressThatIsNotHttp() {
        runner.withPropertyValues("app.cors.allowed-origin=https://app.example.org", "app.security.jwks-uri=file:///etc/keys")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void acceptsAFirstAdministratorSubjectAndRejectsOneWithSpaces() {
        runner.withPropertyValues(
                        "app.cors.allowed-origin=https://app.example.org", "app.security.first-administrator-subject=abc-123")
                .run(context -> assertThat(context.getBean(AppProperties.class).security().firstAdministratorSubject())
                        .isEqualTo("abc-123"));
        runner.withPropertyValues(
                        "app.cors.allowed-origin=https://app.example.org", "app.security.first-administrator-subject=two words")
                .run(context -> assertThat(context).hasFailed());
    }
}
