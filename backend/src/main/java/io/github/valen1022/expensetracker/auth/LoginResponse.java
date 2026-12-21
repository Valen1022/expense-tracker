package io.github.valen1022.expensetracker.auth;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, UserResponse user) {

    public static LoginResponse bearer(TokenService.IssuedToken token, UserResponse user) {
        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(), user);
    }
}
