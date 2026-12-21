package io.github.valen1022.expensetracker.auth;

import io.github.valen1022.expensetracker.user.User;

public record UserResponse(Long id, String email, String displayName) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName());
    }
}
