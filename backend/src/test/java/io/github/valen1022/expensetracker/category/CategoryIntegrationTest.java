package io.github.valen1022.expensetracker.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** TC-17 and TC-18 from the dossier, plus the ownership and validation rules of US-06. */
class CategoryIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    /** Registers a user through the API and returns the Authorization header value from a real login. */
    private String signUp(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"displayName\":\"Test\",\"password\":\"12345678\"}".formatted(email)))
                .andExpect(status().isCreated());
        MvcResult login = mvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"12345678\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return "Bearer " + mapper.readTree(login.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private ResultActions create(String auth, String name, String type) throws Exception {
        return mvc.perform(post("/api/v1/categories")
                .header("Authorization", auth)
                .contentType(APPLICATION_JSON)
                .content("{\"name\":\"%s\",\"type\":\"%s\"}".formatted(name, type)));
    }

    private ResultActions patchCategory(String auth, long id, String json) throws Exception {
        return mvc.perform(patch("/api/v1/categories/" + id)
                .header("Authorization", auth)
                .contentType(APPLICATION_JSON)
                .content(json));
    }

    private List<String> names(String auth, String query) throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/categories" + query).header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        List<String> names = new ArrayList<>();
        for (JsonNode item : mapper.readTree(result.getResponse().getContentAsString())) {
            names.add(item.get("name").asText());
        }
        return names;
    }

    private long idOf(String auth, String name) throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/categories?includeArchived=true").header("Authorization", auth))
                .andReturn();
        for (JsonNode item : mapper.readTree(result.getResponse().getContentAsString())) {
            if (item.get("name").asText().equals(name)) return item.get("id").asLong();
        }
        throw new AssertionError("No category named " + name);
    }

    private long insertTransaction(String email, long categoryId) {
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
        jdbc.update(
                "INSERT INTO transactions (user_id, category_id, amount, transaction_date, note) VALUES (?, ?, 45000.00, '2026-12-17', 'Lunch')",
                userId, categoryId);
        return jdbc.queryForObject("SELECT MAX(id) FROM transactions", Long.class);
    }

    @Test
    void aNewUserSeesTheTenDefaultsInSeedOrder() throws Exception {
        String rani = signUp("rani@example.com");

        assertThat(names(rani, "")).containsExactly(
                "Food and drink", "Transport", "Bills and utilities", "Shopping", "Health", "Entertainment",
                "Education", "Other expense", "Salary", "Other income");
        assertThat(names(rani, "?type=INCOME")).containsExactly("Salary", "Other income");
        assertThat(names(rani, "?type=EXPENSE")).hasSize(8);
    }

    @Test
    void createAddsACategoryThatShowsUpInTheList() throws Exception {
        String rani = signUp("rani@example.com");

        create(rani, "  Pets  ", "EXPENSE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Pets"))
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.archived").value(false));

        assertThat(names(rani, "?type=EXPENSE")).endsWith("Pets").hasSize(9);
    }

    @Test
    void tc17_aDuplicateNameOfTheSameTypeAnswers409IgnoringCase() throws Exception {
        String rani = signUp("rani@example.com");

        create(rani, "Food and drink", "EXPENSE")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This category already exists"));
        create(rani, "FOOD AND DRINK", "EXPENSE").andExpect(status().isConflict());
        create(rani, "  food and drink ", "EXPENSE").andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM categories", Integer.class)).isEqualTo(10);
    }

    @Test
    void theSameNameIsFineForTheOtherTypeAndForAnotherUser() throws Exception {
        String rani = signUp("rani@example.com");
        String budi = signUp("budi@example.com");

        create(rani, "Food and drink", "INCOME").andExpect(status().isCreated());
        create(budi, "Pets", "EXPENSE").andExpect(status().isCreated());
        create(rani, "Pets", "EXPENSE").andExpect(status().isCreated());
    }

    @Test
    void aDuplicateAlsoCountsWhenTheOldOneIsArchived() throws Exception {
        String rani = signUp("rani@example.com");
        long id = idOf(rani, "Transport");
        patchCategory(rani, id, "{\"archived\":true}").andExpect(status().isOk());

        create(rani, "Transport", "EXPENSE").andExpect(status().isConflict());
    }

    @Test
    void createValidatesTheInputAndStoresNothing() throws Exception {
        String rani = signUp("rani@example.com");

        create(rani, "   ", "EXPENSE").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists());
        create(rani, "x".repeat(61), "EXPENSE").andExpect(status().isBadRequest());
        create(rani, "Pets", "SAVINGS").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'type')]").exists());

        create(rani, "x".repeat(60), "EXPENSE").andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM categories", Integer.class)).isEqualTo(11);
    }

    @Test
    void renamingShowsTheNewNameOnPastTransactions() throws Exception {
        String rani = signUp("rani@example.com");
        long food = idOf(rani, "Food and drink");
        long transaction = insertTransaction("rani@example.com", food);

        patchCategory(rani, food, "{\"name\":\"Groceries\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Groceries"))
                .andExpect(jsonPath("$.id").value(food));

        String shown = jdbc.queryForObject(
                "SELECT c.name FROM transactions t JOIN categories c ON c.id = t.category_id WHERE t.id = ?",
                String.class, transaction);
        assertThat(shown).isEqualTo("Groceries");
    }

    @Test
    void renamingToAnotherCategorysNameAnswers409() throws Exception {
        String rani = signUp("rani@example.com");
        long food = idOf(rani, "Food and drink");

        patchCategory(rani, food, "{\"name\":\"transport\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This category already exists"));

        assertThat(names(rani, "")).contains("Food and drink");
    }

    @Test
    void changingOnlyTheLetterCaseOfItsOwnNameWorks() throws Exception {
        String rani = signUp("rani@example.com");
        long food = idOf(rani, "Food and drink");

        patchCategory(rani, food, "{\"name\":\"FOOD AND DRINK\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("FOOD AND DRINK"));
    }

    @Test
    void tc18_archivingAUsedCategoryHidesItFromTheDefaultListButKeepsOldTransactions() throws Exception {
        String rani = signUp("rani@example.com");
        long food = idOf(rani, "Food and drink");
        long transaction = insertTransaction("rani@example.com", food);

        patchCategory(rani, food, "{\"archived\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));

        assertThat(names(rani, "")).doesNotContain("Food and drink").hasSize(9);
        assertThat(names(rani, "?includeArchived=true")).contains("Food and drink").hasSize(10);
        assertThat(names(rani, "?type=EXPENSE&includeArchived=true")).contains("Food and drink");
        String shown = jdbc.queryForObject(
                "SELECT c.name FROM transactions t JOIN categories c ON c.id = t.category_id WHERE t.id = ?",
                String.class, transaction);
        assertThat(shown).isEqualTo("Food and drink");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Integer.class)).isEqualTo(1);
    }

    @Test
    void anArchivedCategoryCanBeRestored() throws Exception {
        String rani = signUp("rani@example.com");
        long id = idOf(rani, "Transport");
        patchCategory(rani, id, "{\"archived\":true}").andExpect(status().isOk());

        patchCategory(rani, id, "{\"archived\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));

        assertThat(names(rani, "")).contains("Transport");
    }

    @Test
    void renameAndArchiveInOneRequest() throws Exception {
        String rani = signUp("rani@example.com");
        long id = idOf(rani, "Shopping");

        patchCategory(rani, id, "{\"name\":\"Gifts\",\"archived\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Gifts"))
                .andExpect(jsonPath("$.archived").value(true));
    }

    @Test
    void theTypeCannotBeChangedByAPatch() throws Exception {
        String rani = signUp("rani@example.com");
        long id = idOf(rani, "Salary");

        patchCategory(rani, id, "{\"type\":\"EXPENSE\",\"archived\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("INCOME"));
    }

    @Test
    void anEmptyOrInvalidPatchAnswers400() throws Exception {
        String rani = signUp("rani@example.com");
        long id = idOf(rani, "Shopping");

        patchCategory(rani, id, "{}").andExpect(status().isBadRequest());
        patchCategory(rani, id, "{\"name\":\"   \"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists());
        patchCategory(rani, id, "{\"name\":\"" + "x".repeat(61) + "\"}").andExpect(status().isBadRequest());
        assertThat(names(rani, "")).contains("Shopping");
    }

    @Test
    void anotherUsersCategoryIsInvisibleAndUntouchable() throws Exception {
        String rani = signUp("rani@example.com");
        String budi = signUp("budi@example.com");
        long raniFood = idOf(rani, "Food and drink");
        create(rani, "Pets", "EXPENSE").andExpect(status().isCreated());

        assertThat(names(budi, "")).doesNotContain("Pets").hasSize(10);
        patchCategory(budi, raniFood, "{\"name\":\"Hacked\"}").andExpect(status().isNotFound());
        patchCategory(budi, raniFood, "{\"archived\":true}").andExpect(status().isNotFound());
        patchCategory(budi, 9_999_999L, "{\"archived\":true}").andExpect(status().isNotFound());

        assertThat(names(rani, "")).contains("Food and drink").doesNotContain("Hacked");
    }

    @Test
    void thereIsNoDelete() throws Exception {
        String rani = signUp("rani@example.com");
        long id = idOf(rani, "Shopping");

        mvc.perform(delete("/api/v1/categories/" + id).header("Authorization", rani))
                .andExpect(status().isMethodNotAllowed());

        assertThat(names(rani, "")).contains("Shopping");
    }

    @Test
    void withoutATokenEveryCategoryEndpointAnswers401() throws Exception {
        mvc.perform(get("/api/v1/categories")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/categories").contentType(APPLICATION_JSON).content("{\"name\":\"Pets\",\"type\":\"EXPENSE\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/categories/1").contentType(APPLICATION_JSON).content("{\"archived\":true}"))
                .andExpect(status().isUnauthorized());
    }
}
