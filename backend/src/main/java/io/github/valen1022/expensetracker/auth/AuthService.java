package io.github.valen1022.expensetracker.auth;

import io.github.valen1022.expensetracker.category.CategoryRepository;
import io.github.valen1022.expensetracker.category.DefaultCategories;
import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.user.User;
import io.github.valen1022.expensetracker.user.UserRepository;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    static final String EMAIL_TAKEN = "This email is already registered";
    /** BCrypt reads only the first 72 bytes, so a longer password would be silently cut. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final CategoryRepository categories;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository users, CategoryRepository categories, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.categories = categories;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.invalidField("password", "must be at most " + MAX_PASSWORD_BYTES + " bytes");
        }
        if (users.existsByEmail(request.email())) {
            throw ApiException.conflict(EMAIL_TAKEN);
        }
        User user;
        try {
            user = users.saveAndFlush(new User(
                    request.email(), passwordEncoder.encode(request.password()), request.displayName()));
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same email arrived together; the unique index let only one in.
            throw ApiException.conflict(EMAIL_TAKEN);
        }
        categories.saveAll(DefaultCategories.forUser(user.getId()));
        return UserResponse.from(user);
    }
}
