package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import io.github.valen1022.expensetracker.support.TestTokens;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** TC-07 to TC-10 from the dossier, the 401 half of TC-06, the paging basics of US-05 and the ownership rules. */
class TransactionIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    JwtEncoder jwtEncoder;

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

    private long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    /** The ID of one of the ten default categories a new user gets. */
    private long categoryId(String email, String name) {
        return jdbc.queryForObject(
                "SELECT id FROM categories WHERE user_id = ? AND name = ?", Long.class, userId(email), name);
    }

    private ResultActions addTransaction(String auth, Object categoryId, String amount, String date, String note)
            throws Exception {
        String json = "{\"categoryId\":%s,\"amount\":%s,\"transactionDate\":\"%s\",\"note\":%s}"
                .formatted(categoryId, amount, date, note == null ? "null" : "\"" + note + "\"");
        return mvc.perform(post("/api/v1/transactions")
                .header("Authorization", auth)
                .contentType(APPLICATION_JSON)
                .content(json));
    }

    private JsonNode list(String auth, String query) throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/transactions" + query).header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private long countRows() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Long.class);
    }

    /** Inserts straight into the table, for tests that need many rows without 45 HTTP calls. */
    private void seed(String email, long categoryId, int rows) {
        long userId = userId(email);
        for (int i = 0; i < rows; i++) {
            jdbc.update(
                    "INSERT INTO transactions (user_id, category_id, amount, transaction_date, note) VALUES (?, ?, ?, DATE_ADD('2026-11-01', INTERVAL ? DAY), ?)",
                    userId, categoryId, new BigDecimal(i + 1).setScale(2), i, "Row " + i);
        }
    }

    // ----------------------------------------------------------------------------------------- TC-07

    @Test
    void tc07_addAnExpenseAnswers201WithTheTypeOfItsCategoryAndShowsFirstInTheList() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");

        MvcResult created = addTransaction(auth, food, "45000.00", "2026-12-17", "Lunch with team")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.categoryId").value(food))
                .andExpect(jsonPath("$.categoryName").value("Food and drink"))
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.transactionDate").value("2026-12-17"))
                .andExpect(jsonPath("$.note").value("Lunch with team"))
                .andExpect(jsonPath("$.createdAt").isString())
                .andReturn();
        // The amount keeps its two decimals in the JSON text.
        assertThat(created.getResponse().getContentAsString()).contains("\"amount\":45000.00");

        JsonNode page = list(auth, "");
        assertThat(page.get("content")).hasSize(1);
        assertThat(page.get("content").get(0).get("note").asText()).isEqualTo("Lunch with team");
        assertThat(page.get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void anIncomeCategoryMakesAnIncomeTransactionAndAnAmountWithoutDecimalsIsStoredWithTwo() throws Exception {
        String auth = signUp("rani@example.com");
        long salary = categoryId("rani@example.com", "Salary");

        MvcResult created = addTransaction(auth, salary, "8500000", "2026-12-01", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("INCOME"))
                .andExpect(jsonPath("$.note").doesNotExist())
                .andReturn();

        assertThat(created.getResponse().getContentAsString()).contains("\"amount\":8500000.00");
        assertThat(jdbc.queryForObject("SELECT amount FROM transactions", BigDecimal.class))
                .isEqualByComparingTo("8500000.00");
    }

    @Test
    void theListIsNewestDateFirstAndTheNewestIdWinsOnTheSameDay() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        addTransaction(auth, food, "10", "2026-12-10", "old but added first").andExpect(status().isCreated());
        addTransaction(auth, food, "20", "2026-12-17", "same day, added first").andExpect(status().isCreated());
        addTransaction(auth, food, "30", "2026-12-17", "same day, added second").andExpect(status().isCreated());
        addTransaction(auth, food, "40", "2026-12-12", "middle").andExpect(status().isCreated());

        List<String> notes = new ArrayList<>();
        list(auth, "").get("content").forEach(row -> notes.add(row.get("note").asText()));

        assertThat(notes).containsExactly("same day, added second", "same day, added first", "middle", "old but added first");
    }

    @Test
    void anOutOfRangeDateIsA400WithAFieldErrorAndNeverAServerError() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");

        for (String date : new String[] {"+10000-01-01", "-0001-01-01", "0001-01-01", "1999-12-31", "2100-01-01"}) {
            addTransaction(auth, food, "10", date, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("transactionDate"));
        }
        addTransaction(auth, food, "10", "2026-02-30", null).andExpect(status().isBadRequest());
        assertThat(countRows()).isZero();

        addTransaction(auth, food, "10", "2000-01-01", null).andExpect(status().isCreated());
        addTransaction(auth, food, "10", "2099-12-31", null).andExpect(status().isCreated());
        assertThat(countRows()).isEqualTo(2);
    }

    @Test
    void aBlankNoteIsStoredAsNoNote() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");

        addTransaction(auth, food, "10", "2026-12-17", "   ").andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("SELECT note FROM transactions", String.class)).isNull();
    }

    // ----------------------------------------------------------------------------------------- TC-08

    @Test
    void tc08_amountBoundaries() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");

        addTransaction(auth, food, "0", "2026-12-17", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
        addTransaction(auth, food, "-5", "2026-12-17", null).andExpect(status().isBadRequest());
        addTransaction(auth, food, "10.123", "2026-12-17", null).andExpect(status().isBadRequest());
        assertThat(countRows()).isZero();

        addTransaction(auth, food, "999999999999.99", "2026-12-17", null).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT amount FROM transactions", BigDecimal.class))
                .isEqualByComparingTo("999999999999.99");

        addTransaction(auth, food, "1000000000000.00", "2026-12-17", null).andExpect(status().isBadRequest());
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void theSmallestAmountIsOneCent() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");

        addTransaction(auth, food, "0.01", "2026-12-17", null).andExpect(status().isCreated());
        addTransaction(auth, food, "0.001", "2026-12-17", null).andExpect(status().isBadRequest());

        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void validationErrorsComeBeforeTheCategoryLookup() throws Exception {
        String auth = signUp("rani@example.com");

        // The category does not exist either, but the bad amount is reported first.
        addTransaction(auth, 999999, "0", "2026-12-17", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
    }

    // ----------------------------------------------------------------------------------------- TC-09, TC-10

    @Test
    void tc09_anotherUsersCategoryAnswers404AndCreatesNoRow() throws Exception {
        String rani = signUp("rani@example.com");
        signUp("budi@example.com");
        long budisFood = categoryId("budi@example.com", "Food and drink");

        addTransaction(rani, budisFood, "10", "2026-12-17", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Category not found"));

        assertThat(countRows()).isZero();
    }

    @Test
    void anUnknownCategoryLooksExactlyLikeSomeoneElsesCategory() throws Exception {
        String rani = signUp("rani@example.com");

        addTransaction(rani, 999999, "10", "2026-12-17", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Category not found"));

        assertThat(countRows()).isZero();
    }

    @Test
    void tc10_anArchivedCategoryAnswers400WithAFieldErrorOnCategoryId() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        jdbc.update("UPDATE categories SET archived = TRUE WHERE id = ?", food);

        addTransaction(auth, food, "10", "2026-12-17", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("categoryId"));

        assertThat(countRows()).isZero();
    }

    // ----------------------------------------------------------------------------------------- list, paging, ownership

    @Test
    void theListShowsOnlyTheCallersTransactionsAndTotals() throws Exception {
        String rani = signUp("rani@example.com");
        String budi = signUp("budi@example.com");
        addTransaction(rani, categoryId("rani@example.com", "Food and drink"), "100.50", "2026-12-17", "Rani lunch")
                .andExpect(status().isCreated());
        addTransaction(budi, categoryId("budi@example.com", "Transport"), "7", "2026-12-17", "Budi bus")
                .andExpect(status().isCreated());

        JsonNode raniPage = list(rani, "");
        JsonNode budiPage = list(budi, "");

        assertThat(raniPage.get("content")).hasSize(1);
        assertThat(raniPage.get("content").get(0).get("note").asText()).isEqualTo("Rani lunch");
        assertThat(raniPage.get("totalAmount").decimalValue()).isEqualByComparingTo("100.50");
        assertThat(budiPage.get("content")).hasSize(1);
        assertThat(budiPage.get("content").get(0).get("note").asText()).isEqualTo("Budi bus");
        assertThat(budiPage.get("totalAmount").decimalValue()).isEqualByComparingTo("7");
    }

    @Test
    void anEmptyListIsAnEmptyPageWithAZeroTotal() throws Exception {
        String auth = signUp("rani@example.com");

        JsonNode page = list(auth, "");

        assertThat(page.get("content")).isEmpty();
        assertThat(page.get("page").asInt()).isEqualTo(1);
        assertThat(page.get("size").asInt()).isEqualTo(20);
        assertThat(page.get("totalElements").asLong()).isZero();
        assertThat(page.get("totalPages").asInt()).isZero();
        assertThat(page.get("totalAmount").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void pagingFortyFiveRowsGivesTwentyTwentyAndFive() throws Exception {
        String auth = signUp("rani@example.com");
        seed("rani@example.com", categoryId("rani@example.com", "Food and drink"), 45);

        JsonNode first = list(auth, "?page=1&size=20");
        JsonNode third = list(auth, "?page=3&size=20");
        JsonNode beyond = list(auth, "?page=4&size=20");

        assertThat(first.get("content")).hasSize(20);
        assertThat(first.get("totalElements").asLong()).isEqualTo(45);
        assertThat(first.get("totalPages").asInt()).isEqualTo(3);
        // Row 44 has the latest date, so it comes first; the plain sum of 1..45 is 1035.
        assertThat(first.get("content").get(0).get("note").asText()).isEqualTo("Row 44");
        assertThat(first.get("totalAmount").decimalValue()).isEqualByComparingTo("1035.00");
        assertThat(third.get("content")).hasSize(5);
        assertThat(third.get("content").get(4).get("note").asText()).isEqualTo("Row 0");
        assertThat(third.get("totalAmount").decimalValue()).isEqualByComparingTo("1035.00");
        assertThat(beyond.get("content")).isEmpty();
    }

    @Test
    void aSizeAboveTheCapIsCutToOneHundredAndBadPagingIsA400() throws Exception {
        String auth = signUp("rani@example.com");

        assertThat(list(auth, "?size=500").get("size").asInt()).isEqualTo(100);

        mvc.perform(get("/api/v1/transactions?page=0").header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("page"));
        mvc.perform(get("/api/v1/transactions?size=0").header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("size"));
        mvc.perform(get("/api/v1/transactions?page=abc").header("Authorization", auth))
                .andExpect(status().isBadRequest());
    }

    // ----------------------------------------------------------------------------------------- TC-06 (transactions half)

    @Test
    void tc06_noTokenAndAnExpiredTokenAnswer401() throws Exception {
        String auth = signUp("rani@example.com");
        long userId = userId("rani@example.com");

        mvc.perform(get("/api/v1/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/transactions").header("Authorization", TestTokens.expired(jwtEncoder, userId)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mvc.perform(post("/api/v1/transactions").contentType(APPLICATION_JSON)
                        .content("{\"categoryId\":1,\"amount\":10,\"transactionDate\":\"2026-12-17\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(countRows()).isZero();
        // A good token still works, so the 401s above were about the token.
        mvc.perform(get("/api/v1/transactions").header("Authorization", auth)).andExpect(status().isOk());
    }
}
