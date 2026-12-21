package io.github.valen1022.expensetracker.common;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;

/** The error body every endpoint returns. */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {
    }

    public static ApiError of(HttpStatus status, String message, String path, List<FieldError> fieldErrors) {
        return new ApiError(
                Instant.now().truncatedTo(ChronoUnit.MILLIS),
                status.value(),
                status.getReasonPhrase(),
                message,
                path,
                fieldErrors);
    }

    public static ApiError of(HttpStatus status, String message, String path) {
        return of(status, message, path, List.of());
    }
}
