package io.github.valen1022.expensetracker.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Only these origins may call the API from a browser. */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(List<String> allowedOrigins) {
}
