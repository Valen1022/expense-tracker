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
    /** One message for an unknown email and a wrong password, so the answer never says which one failed. */
    static final String BAD_CREDENTIALS = "Email or password is wrong";
    /** BCrypt reads only the first 72 bytes, so a longer password would be silently cut. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final CategoryRepository categories;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    /** Checked when the email is unknown, so both failures cost about the same time. */
    private final String decoyHash;

    public AuthService(
            UserRepository users,
            CategoryRepository categories,
            PasswordEncoder passwordEncoder,
            TokenService tokens) {
        this.users = users;
        this.categories = categories;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.decoyHash = passwordEncoder.encode("decoy-password-never-used-by-anyone");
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

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = users.findByEmail(request.email()).orElse(null);
        // A password longer than 72 bytes cannot belong to any account: registration refuses them.
        boolean tooLong = request.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
        boolean matches = !tooLong
                && passwordEncoder.matches(request.password(), user == null ? decoyHash : user.getPasswordHash());
        if (user == null || !matches) {
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        return LoginResponse.bearer(tokens.issue(user), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public UserResponse me(long userId) {
        // The token is valid but the account is gone: treat it like any other bad token.
        return users.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
    }
}
