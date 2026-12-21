package io.github.valen1022.expensetracker.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.valen1022.expensetracker.config.JwtProperties;
import io.github.valen1022.expensetracker.config.SecurityConfig;
import io.github.valen1022.expensetracker.user.User;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/** The token that TokenService signs must be accepted by the same decoder the API uses. */
class TokenServiceTest {

    private static final String SECRET = "unit-test-signing-key-0123456789-abcdefghij";

    private static User user(long id) {
        User user = new User("rani@example.com", "hash", "Rani");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static TokenService service(int expiryHours) {
        JwtProperties properties = new JwtProperties(SECRET, expiryHours);
        JwtEncoder encoder = new SecurityConfig().jwtEncoder(properties);
        return new TokenService(encoder, properties, Clock.systemUTC());
    }

    private static Jwt decode(String token) {
        JwtDecoder decoder = new SecurityConfig().jwtDecoder(new JwtProperties(SECRET, 8));
        return decoder.decode(token);
    }

    @Test
    void tokenCarriesTheUserIdAndIsValidFor8Hours() {
        TokenService.IssuedToken issued = service(8).issue(user(7L));

        Jwt jwt = decode(issued.value());

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(8));
        assertThat(issued.expiresInSeconds()).isEqualTo(28800);
    }

    @Test
    void lifetimeFollowsTheConfiguredHours() {
        TokenService.IssuedToken issued = service(1).issue(user(7L));

        assertThat(issued.expiresInSeconds()).isEqualTo(3600);
        assertThat(Duration.between(decode(issued.value()).getIssuedAt(), decode(issued.value()).getExpiresAt()))
                .isEqualTo(Duration.ofHours(1));
    }
}
