package io.github.valen1022.expensetracker.auth;

import io.github.valen1022.expensetracker.common.ApiException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Reads the caller's ID from the validated token. Every query uses this ID, never one sent in the
 * request, so a user can only reach their own data.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static long id(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            // A token we signed always has a numeric subject. Anything else is not ours.
            throw ApiException.unauthorized("Authentication is required");
        }
    }
}
