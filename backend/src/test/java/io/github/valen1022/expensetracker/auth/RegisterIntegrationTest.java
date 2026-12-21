package io.github.valen1022.expensetracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** TC-01, TC-02, TC-03 and TC-25 from the dossier, plus the invalid-email case of US-01. */
class RegisterIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    private ResultActions register(String email, String name, String password) throws Exception {
        String body = """
                {"email": "%s", "displayName": "%s", "password": "%s"}
                """.formatted(email, name, password);
        return mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(body));
    }

    @Test
    void tc01_validRegistrationCreatesUserAndTenDefaultCategories() throws Exception {
        register("rani@example.com", "Rani", "12345678")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("rani@example.com"))
                .andExpect(jsonPath("$.displayName").value("Rani"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'rani@example.com'", Long.class);
        Integer categories = jdbc.queryForObject("SELECT COUNT(*) FROM categories WHERE user_id = ?", Integer.class, userId);
        Integer expense = jdbc.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE user_id = ? AND type = 'EXPENSE'", Integer.class, userId);
        assertThat(categories).isEqualTo(10);
        assertThat(expense).isEqualTo(8);
    }

    @Test
    void tc02_duplicateEmailAnswers409EvenWithDifferentLetterCase() throws Exception {
        register("rani@example.com", "Rani", "12345678").andExpect(status().isCreated());

        register("rani@example.com", "Rani", "12345678")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This email is already registered"));
        register("RANI@Example.COM", "Rani", "12345678")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This email is already registered"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM categories", Integer.class)).isEqualTo(10);
    }

    @Test
    void tc03_shortPasswordAnswers400WithFieldErrorOnPassword() throws Exception {
        register("rani@example.com", "Rani", "1234567")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'password')]").exists());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
    }

    @Test
    void invalidEmailAnswers400WithFieldErrorOnEmail() throws Exception {
        register("not-an-email", "Rani", "12345678")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'email')]").exists());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
    }

    @Test
    void tc25_passwordIsStoredAsBcryptHash() throws Exception {
        register("rani@example.com", "Rani", "12345678").andExpect(status().isCreated());

        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = 'rani@example.com'", String.class);
        assertThat(hash).isNotEqualTo("12345678").matches("^\\$2[aby]\\$\\d{2}\\$.{53}$");
    }
}
