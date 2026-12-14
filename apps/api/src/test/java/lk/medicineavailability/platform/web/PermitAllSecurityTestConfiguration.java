package lk.medicineavailability.platform.web;

import lk.medicineavailability.identity.IdentityService;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Web slice tests check errors, CORS, headers and rate limiting, not sign-in, which has its own
 * full-stack test. This lets their requests through and stands in for the identity service that the
 * slice does not load.
 */
@TestConfiguration
class PermitAllSecurityTestConfiguration {

    @Bean
    SecurityFilterChain permitAll(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }

    @Bean
    IdentityService identityService() {
        return Mockito.mock(IdentityService.class);
    }
}
