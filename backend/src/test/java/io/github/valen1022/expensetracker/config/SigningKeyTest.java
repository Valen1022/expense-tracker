package io.github.valen1022.expensetracker.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SigningKeyTest {

    @Test
    void startupFailsWhenTheSecretIsMissingOrShort() {
        assertThatThrownBy(() -> new SecurityConfig().jwtDecoder(new JwtProperties(null, 8)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> new SecurityConfig().jwtDecoder(new JwtProperties("too-short", 8)))
                .isInstanceOf(IllegalStateException.class);
    }
}
