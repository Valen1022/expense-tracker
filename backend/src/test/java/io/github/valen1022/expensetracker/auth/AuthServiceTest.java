package io.github.valen1022.expensetracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.valen1022.expensetracker.category.Category;
import io.github.valen1022.expensetracker.category.CategoryRepository;
import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.user.User;
import io.github.valen1022.expensetracker.user.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    UserRepository users;

    @Mock
    CategoryRepository categories;

    @Mock
    TokenService tokens;

    final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, categories, encoder, tokens);
    }

    private static User persisted(User user, long id) {
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void registerHashesThePasswordAndSeedsTenCategories() {
        when(users.existsByEmail("rani@example.com")).thenReturn(false);
        when(users.saveAndFlush(any(User.class))).thenAnswer(inv -> persisted(inv.getArgument(0), 7L));

        UserResponse response = service.register(new RegisterRequest("Rani@Example.com", " Rani ", "12345678"));

        assertThat(response).isEqualTo(new UserResponse(7L, "rani@example.com", "Rani"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("12345678");
        assertThat(encoder.matches("12345678", saved.getValue().getPasswordHash())).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Category>> seeded = ArgumentCaptor.forClass(List.class);
        verify(categories).saveAll(seeded.capture());
        assertThat(seeded.getValue()).hasSize(10).allMatch(c -> c.getUserId() == 7L);
        assertThat(seeded.getValue().stream().filter(c -> c.getType() == CategoryType.EXPENSE)).hasSize(8);
        assertThat(seeded.getValue().stream().filter(c -> c.getType() == CategoryType.INCOME)).hasSize(2);
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyTaken() {
        when(users.existsByEmail("rani@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("rani@example.com", "Rani", "12345678")))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getMessage()).isEqualTo("This email is already registered");
                });
        verify(users, never()).saveAndFlush(any());
        verify(categories, never()).saveAll(any());
    }

    @Test
    void registerTurnsARaceOnTheUniqueIndexInto409() {
        when(users.existsByEmail("rani@example.com")).thenReturn(false);
        when(users.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> service.register(new RegisterRequest("rani@example.com", "Rani", "12345678")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(categories, never()).saveAll(any());
    }

    @Test
    void registerRejectsAPasswordLongerThan72Bytes() {
        String tooLong = "a".repeat(73);

        assertThatThrownBy(() -> service.register(new RegisterRequest("rani@example.com", "Rani", tooLong)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getFieldErrors()).extracting("field").containsExactly("password");
                });
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void loginWithCorrectCredentialsReturnsABearerTokenAndTheUser() {
        User rani = persisted(new User("rani@example.com", encoder.encode("12345678"), "Rani"), 7L);
        when(users.findByEmail("rani@example.com")).thenReturn(Optional.of(rani));
        when(tokens.issue(rani)).thenReturn(new TokenService.IssuedToken("signed.jwt.value", 28800));

        LoginResponse response = service.login(new LoginRequest(" Rani@Example.com ", "12345678"));

        assertThat(response.accessToken()).isEqualTo("signed.jwt.value");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(28800);
        assertThat(response.user()).isEqualTo(new UserResponse(7L, "rani@example.com", "Rani"));
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameAnswerAndNoToken() {
        User rani = persisted(new User("rani@example.com", encoder.encode("12345678"), "Rani"), 7L);
        when(users.findByEmail("rani@example.com")).thenReturn(Optional.of(rani));
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        ApiException wrongPassword = catchApiException(() -> service.login(new LoginRequest("rani@example.com", "87654321")));
        ApiException unknownEmail = catchApiException(() -> service.login(new LoginRequest("nobody@example.com", "12345678")));

        assertThat(wrongPassword.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(wrongPassword.getMessage()).isEqualTo("Email or password is wrong");
        assertThat(unknownEmail.getStatus()).isEqualTo(wrongPassword.getStatus());
        assertThat(unknownEmail.getMessage()).isEqualTo(wrongPassword.getMessage());
        verify(tokens, never()).issue(any());
    }

    @Test
    void aPasswordLongerThan72BytesIsRejectedAsWrongCredentials() {
        User rani = persisted(new User("rani@example.com", encoder.encode("12345678"), "Rani"), 7L);
        when(users.findByEmail("rani@example.com")).thenReturn(Optional.of(rani));

        ApiException error = catchApiException(() -> service.login(new LoginRequest("rani@example.com", "x".repeat(73))));

        assertThat(error.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(tokens, never()).issue(any());
    }

    @Test
    void meReturnsTheUserForAKnownId() {
        User rani = persisted(new User("rani@example.com", "hash", "Rani"), 7L);
        when(users.findById(7L)).thenReturn(Optional.of(rani));

        assertThat(service.me(7L)).isEqualTo(new UserResponse(7L, "rani@example.com", "Rani"));
    }

    @Test
    void meAnswers401WhenTheAccountNoLongerExists() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThat(catchApiException(() -> service.me(99L)).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private static ApiException catchApiException(Runnable call) {
        return (ApiException) catchThrowable(call::run);
    }
}
