package io.github.valen1022.expensetracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** secret comes from the JWT_SECRET environment variable and must be at least 32 bytes. */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, int expiryHours) {
}
