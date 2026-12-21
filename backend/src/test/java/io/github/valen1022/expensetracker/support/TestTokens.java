package io.github.valen1022.expensetracker.support;

import java.time.Duration;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

/** Signs tokens with the application's own encoder, so tests can act as any user without a login call. */
public final class TestTokens {

    private TestTokens() {
    }

    /** A token for the given user, valid for one hour. */
    public static String bearer(JwtEncoder encoder, long userId) {
        return "Bearer " + sign(encoder, userId, Instant.now().minus(Duration.ofMinutes(1)), Instant.now().plus(Duration.ofHours(1)));
    }

    /** A correctly signed token that ran out a minute ago. */
    public static String expired(JwtEncoder encoder, long userId) {
        return "Bearer " + sign(encoder, userId, Instant.now().minus(Duration.ofHours(9)), Instant.now().minusSeconds(60));
    }

    private static String sign(JwtEncoder encoder, long userId, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
