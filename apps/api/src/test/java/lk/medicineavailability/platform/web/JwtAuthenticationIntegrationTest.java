package lk.medicineavailability.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import lk.medicineavailability.PostgresTestConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Sends real signed tokens through the real decoder. The signing key and the key set endpoint
 * belong to the test, so signature, issuer, audience and expiry checks are all exercised.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, JwtAuthenticationIntegrationTest.ProbeController.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class JwtAuthenticationIntegrationTest {

    private static final String ISSUER = "https://issuer.test/oauth2/token";
    private static final String AUDIENCE = "medicine-api";
    private static final String FIRST_ADMIN = "bootstrap-admin-subject";

    private static final RSAKey SIGNING_KEY = generateKey("signing-key");
    private static final RSAKey OTHER_KEY = generateKey("signing-key");
    private static final HttpServer KEY_SERVER = startKeyServer();

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("app.security.issuer", () -> ISSUER);
        registry.add("app.security.audience", () -> AUDIENCE);
        registry.add("app.security.jwks-uri", () -> "http://localhost:" + KEY_SERVER.getAddress().getPort() + "/jwks");
        registry.add("app.security.first-administrator-subject", () -> FIRST_ADMIN);
    }

    @AfterAll
    static void stopKeyServer() {
        KEY_SERVER.stop(0);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---- who is let in --------------------------------------------------------------------

    @Test
    void answersUnauthorizedWithProblemDetailsWhenThereIsNoToken() throws Exception {
        mockMvc.perform(get("/api/v1/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void acceptsAnAccessTokenTypedAsAtJwt() throws Exception {
        // RFC 9068 access tokens, such as those from WSO2 Identity Server, carry the type at+jwt.
        mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(typedToken("at+jwt"))))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsATokenWithAnUnexpectedType() throws Exception {
        mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(typedToken("secevent+jwt"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsAValidToken() throws Exception {
        mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(token(claims()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("staff-1"));
    }

    @Test
    void rejectsAnExpiredToken() throws Exception {
        rejected(token(claims().expirationTime(Date.from(Instant.now().minusSeconds(3600)))));
    }

    @Test
    void rejectsATokenThatIsNotValidYet() throws Exception {
        rejected(token(claims().notBeforeTime(Date.from(Instant.now().plusSeconds(3600)))));
    }

    @Test
    void rejectsATokenFromAnotherIssuer() throws Exception {
        rejected(token(claims().issuer("https://attacker.test/oauth2/token")));
    }

    @Test
    void rejectsATokenForAnotherAudience() throws Exception {
        rejected(token(claims().audience("another-api")));
    }

    @Test
    void rejectsATokenWithoutAnAudience() throws Exception {
        rejected(token(new JWTClaimsSet.Builder().issuer(ISSUER).subject("staff-1")
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))));
    }

    @Test
    void rejectsATokenSignedWithAnUnknownKey() throws Exception {
        rejected(sign(claims(), OTHER_KEY));
    }

    @Test
    void rejectsATokenWithoutASignature() throws Exception {
        rejected(new PlainJWT(claims().build()).serialize());
    }

    @Test
    void rejectsATokenSignedWithASymmetricAlgorithm() throws Exception {
        // A classic downgrade attack: sign with HMAC using the public key text as the secret.
        byte[] secret = SIGNING_KEY.toPublicJWK().toJSONString().getBytes(StandardCharsets.UTF_8);
        byte[] padded = java.util.Arrays.copyOf(secret, Math.max(secret.length, 64));
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(SIGNING_KEY.getKeyID()).build(), claims().build());
        jwt.sign(new MACSigner(padded));

        rejected(jwt.serialize());
    }

    @Test
    void rejectsATokenWithoutASubject() throws Exception {
        rejected(token(new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE)
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))));
    }

    @Test
    void rejectsMalformedBearerValues() throws Exception {
        rejected("not-a-jwt");
        rejected("a.b.c");
        mockMvc.perform(get("/api/v1/probe").header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void doesNotRevealWhyATokenWasRejected() throws Exception {
        mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(token(claims().issuer("https://attacker.test")))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("attacker"))))
                .andExpect(header().string("WWW-Authenticate", "Bearer error=\"invalid_token\""));
    }

    // ---- roles come from the database, never from the token --------------------------------

    @Test
    void givesTheRoleStoredForTheSubject() throws Exception {
        jdbc.update("insert into app_user (subject, role) values ('staff-1', 'PHARMACY_STAFF')");
        jdbc.update("insert into app_user (subject, role) values ('admin-1', 'ADMIN')");

        authorities("staff-1").andExpect(jsonPath("$.authorities[0]").value("ROLE_PHARMACY_STAFF"))
                .andExpect(jsonPath("$.authorities.length()").value(1));
        authorities("admin-1").andExpect(jsonPath("$.authorities[0]").value("ROLE_ADMIN"))
                .andExpect(jsonPath("$.authorities.length()").value(1));
    }

    @Test
    void givesNoRoleToASubjectThatIsNotRegistered() throws Exception {
        authorities("stranger").andExpect(jsonPath("$.authorities", empty()));
    }

    @Test
    void ignoresRoleGroupAndScopeClaimsInTheToken() throws Exception {
        String token = token(claims().subject("stranger").claim("roles", List.of("ADMIN"))
                .claim("groups", List.of("admin")).claim("role", "ADMIN").claim("scope", "admin openid"));

        mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorities", empty()));
    }

    @Test
    void createsTheFirstAdministratorFromConfigurationAtStartup() throws Exception {
        authorities(FIRST_ADMIN).andExpect(jsonPath("$.authorities[0]").value("ROLE_ADMIN"));
    }

    // ---- what stays public -----------------------------------------------------------------

    @Test
    void keepsThePublicEndpointsOpen() throws Exception {
        mockMvc.perform(get("/api/v1/search").param("medicine", "paracetamol")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/pharmacies/00000000-0000-4000-8000-000000000000"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/pharmacies/00000000-0000-4000-8000-000000000000/availability"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/reports").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void requiresATokenForEverythingElse() throws Exception {
        mockMvc.perform(get("/api/v1/anything-else")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/search")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    // ---- helpers ---------------------------------------------------------------------------

    private void rejected(String token) throws Exception {
        mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private ResultActions authorities(String subject) throws Exception {
        return mockMvc.perform(get("/api/v1/probe").header("Authorization", bearer(token(claims().subject(subject)))))
                .andExpect(status().isOk());
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("staff-1")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)));
    }

    private static String token(JWTClaimsSet.Builder claims) throws JOSEException {
        return sign(claims, SIGNING_KEY);
    }

    private static String typedToken(String type) throws JOSEException {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType(type))
                        .keyID(SIGNING_KEY.getKeyID())
                        .build(),
                claims().build());
        jwt.sign(new RSASSASigner(SIGNING_KEY));
        return jwt.serialize();
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey key) throws JOSEException {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(SIGNING_KEY.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey generateKey(String id) {
        try {
            return new RSAKeyGenerator(2048).keyID(id).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer startKeyServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @RestController
    static class ProbeController {

        @GetMapping("/api/v1/probe")
        java.util.Map<String, Object> probe(Authentication authentication) {
            return java.util.Map.of(
                    "name", authentication.getName(),
                    "authorities", authentication.getAuthorities().stream()
                            .map(Object::toString).collect(Collectors.toList()));
        }
    }
}
