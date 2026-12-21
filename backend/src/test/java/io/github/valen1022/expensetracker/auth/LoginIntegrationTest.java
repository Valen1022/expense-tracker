package io.github.valen1022.expensetracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** TC-04, TC-05 and TC-06 from the dossier, plus the token rules in the API specification. */
class LoginIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    JwtDecoder jwtDecoder;

    private void register(String email, String name, String password) throws Exception {
        String body = """
                {"email": "%s", "displayName": "%s", "password": "%s"}
                """.formatted(email, name, password);
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    private ResultActions login(String email, String password) throws Exception {
        String body = """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
        return mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(body));
    }

    private String loginToken(String email, String password) throws Exception {
        MvcResult result = login(email, password).andExpect(status().isOk()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asText();
    }

    private String tokenWith(JwtEncoder encoder, String subject, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(subject).issuedAt(issuedAt).expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void tc04_loginSucceedsAndMeReturnsTheSameUser() throws Exception {
        register("rani@example.com", "Rani", "12345678");

        MvcResult result = login("rani@example.com", "12345678")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(28800))
                .andExpect(jsonPath("$.user.email").value("rani@example.com"))
                .andExpect(jsonPath("$.user.displayName").value("Rani"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();
        String token = mapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'rani@example.com'", Long.class);

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value("rani@example.com"))
                .andExpect(jsonPath("$.displayName").value("Rani"));
    }

    @Test
    void theTokenCarriesTheUserIdAndExpiresAfterEightHours() throws Exception {
        register("rani@example.com", "Rani", "12345678");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'rani@example.com'", Long.class);

        Jwt jwt = jwtDecoder.decode(loginToken("rani@example.com", "12345678"));

        assertThat(jwt.getSubject()).isEqualTo(String.valueOf(userId));
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(8));
    }

    @Test
    void emailLoginIgnoresLetterCaseAndSurroundingSpaces() throws Exception {
        register("rani@example.com", "Rani", "12345678");

        login(" RANI@Example.COM ", "12345678").andExpect(status().isOk());
    }

    @Test
    void tc05_wrongPasswordAndUnknownEmailGetTheSame401() throws Exception {
        register("rani@example.com", "Rani", "12345678");

        MvcResult wrongPassword = login("rani@example.com", "87654321")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email or password is wrong"))
                .andReturn();
        MvcResult unknownEmail = login("nobody@example.com", "12345678")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email or password is wrong"))
                .andReturn();

        JsonNode a = mapper.readTree(wrongPassword.getResponse().getContentAsString());
        JsonNode b = mapper.readTree(unknownEmail.getResponse().getContentAsString());
        assertThat(a.get("status")).isEqualTo(b.get("status"));
        assertThat(a.get("error")).isEqualTo(b.get("error"));
        assertThat(a.get("message")).isEqualTo(b.get("message"));
        assertThat(a.get("fieldErrors")).isEqualTo(b.get("fieldErrors"));
        assertThat(wrongPassword.getResponse().getContentAsString()).doesNotContain("accessToken");
    }

    @Test
    void loginRejectsABlankPasswordAndABadEmailWith400() throws Exception {
        login("not-an-email", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'password')]").exists());
    }

    @Test
    void tc06_missingTokenAnswers401() throws Exception {
        mvc.perform(get("/api/v1/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void tc06_expiredTokenAnswers401() throws Exception {
        register("rani@example.com", "Rani", "12345678");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'rani@example.com'", Long.class);
        Instant now = Instant.now();
        String expired = tokenWith(jwtEncoder, String.valueOf(userId), now.minus(Duration.ofHours(9)), now.minusSeconds(60));

        mvc.perform(get("/api/v1/transactions").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenSignedWithAnotherKeyIsRefused() throws Exception {
        register("rani@example.com", "Rani", "12345678");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'rani@example.com'", Long.class);
        JwtEncoder stranger = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
                "some-other-key-that-is-long-enough-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        String forged = tokenWith(stranger, String.valueOf(userId), Instant.now(), Instant.now().plus(Duration.ofHours(1)));

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTamperedOrMalformedTokenIsRefused() throws Exception {
        register("rani@example.com", "Rani", "12345678");
        String token = loginToken("rani@example.com", "12345678");
        String tampered = token.substring(0, token.length() - 4) + (token.endsWith("AAAA") ? "BBBB" : "AAAA");

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Basic cmFuaTpwYXNz"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aValidTokenOfADeletedAccountAnswers401() throws Exception {
        register("rani@example.com", "Rani", "12345678");
        String token = loginToken("rani@example.com", "12345678");
        jdbc.update("DELETE FROM users WHERE email = 'rani@example.com'");

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
