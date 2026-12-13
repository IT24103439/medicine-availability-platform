package lk.medicineavailability.platform.web;

import java.util.List;
import lk.medicineavailability.platform.AppProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/** Strict CORS: only the configured frontend origin may call the API from a browser. */
@Configuration
@EnableConfigurationProperties(AppProperties.class)
class WebSecurityConfiguration {

    private static final long PREFLIGHT_CACHE_SECONDS = 3600;

    @Bean
    FilterRegistrationBean<CorsFilter> corsFilter(AppProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(properties.cors().allowedOrigin()));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setExposedHeaders(List.of(RequestIdFilter.HEADER, "Location"));
        // Tokens travel in the Authorization header, so cookies and credentials are not needed.
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(PREFLIGHT_CACHE_SECONDS);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);

        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }
}
