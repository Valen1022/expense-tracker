package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** US-04: read, replace and delete one transaction. TC-11 (edit), TC-12 (delete) and TC-13 (other users) from the dossier. */
class TransactionEditDeleteIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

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

    private long categoryId(String email, String name) {
        return jdbc.queryForObject(
                "SELECT c.id FROM categories c JOIN users u ON u.id = c.user_id WHERE u.email = ? AND c.name = ?",
                Long.class, email, name);
    }

    private static String json(long categoryId, String amount, String date, String note) {
        return "{\"categoryId\":%d,\"amount\":%s,\"transactionDate\":\"%s\",\"note\":%s}"
                .formatted(categoryId, amount, date, note == null ? "null" : "\"" + note + "\"");
    }

    /** Creates a transaction through the API and returns its ID. */
    private long add(String auth, long categoryId, String amount, String date, String note) throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/transactions")
                        .header("Authorization", auth)
                        .contentType(APPLICATION_JSON)
                        .content(json(categoryId, amount, date, note)))
                .andExpect(status().isCreated())
                .andReturn();
        return mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions replace(String auth, long id, String body) throws Exception {
        return mvc.perform(put("/api/v1/transactions/" + id)
                .header("Authorization", auth)
                .contentType(APPLICATION_JSON)
                .content(body));
    }

    private BigDecimal monthTotal(String email, String month) {
        return jdbc.queryForObject(
                "SELECT COALESCE(SUM(t.amount), 0) FROM transactions t JOIN users u ON u.id = t.user_id "
                        + "WHERE u.email = ? AND DATE_FORMAT(t.transaction_date, '%Y-%m') = ?",
                BigDecimal.class, email, month);
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("SELECT * FROM transactions WHERE id = ?", id);
    }

    private long countRows() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Long.class);
    }

    // ----------------------------------------------------------------------------------------- TC-11

    @Test
    void tc11_editingTheAmountAndMovingToTheMonthBeforeUpdatesBothMonthsAndTheRowKeepsItsIdAndCreationTime()
            throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long id = add(auth, food, "100000", "2026-12-17", "Lunch");
        add(auth, food, "50000", "2026-12-03", "Dinner");
        add(auth, food, "20000", "2026-11-20", "Snacks");
        assertThat(monthTotal("rani@example.com", "2026-12")).isEqualByComparingTo("150000");
        assertThat(monthTotal("rani@example.com", "2026-11")).isEqualByComparingTo("20000");
        Object createdAt = row(id).get("created_at");

        replace(auth, id, json(food, "250000.50", "2026-11-15", "Lunch, corrected"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.amount").value(250000.50))
                .andExpect(jsonPath("$.transactionDate").value("2026-11-15"))
                .andExpect(jsonPath("$.note").value("Lunch, corrected"));

        // The totals of both months follow. (The summary endpoint of US-07 will read these same rows.)
        assertThat(monthTotal("rani@example.com", "2026-12")).isEqualByComparingTo("50000");
        assertThat(monthTotal("rani@example.com", "2026-11")).isEqualByComparingTo("270000.50");
        assertThat(countRows()).isEqualTo(3);
        assertThat(row(id).get("created_at")).isEqualTo(createdAt);
        assertThat((LocalDateTime) row(id).get("updated_at")).isAfterOrEqualTo((LocalDateTime) createdAt);
    }

    @Test
    void aPutReplacesTheWholeTransactionSoAnOmittedNoteIsCleared() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long id = add(auth, food, "100", "2026-12-17", "A note");

        replace(auth, id, "{\"categoryId\":%d,\"amount\":100,\"transactionDate\":\"2026-12-17\"}".formatted(food))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").doesNotExist());

        assertThat(row(id).get("note")).isNull();
    }

    @Test
    void movingToAnIncomeCategoryTurnsAnExpenseIntoIncome() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long salary = categoryId("rani@example.com", "Salary");
        long id = add(auth, food, "100", "2026-12-17", null);

        replace(auth, id, json(salary, "100", "2026-12-17", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("INCOME"))
                .andExpect(jsonPath("$.categoryName").value("Salary"));
    }

    @Test
    void aPutIsCheckedLikeAPostAndAFailedPutLeavesTheRowAsItWas() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long id = add(auth, food, "100", "2026-12-17", "Keep me");

        replace(auth, id, json(food, "0", "2026-12-18", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
        replace(auth, id, json(food, "10.123", "2026-12-18", "x")).andExpect(status().isBadRequest());
        replace(auth, id, json(food, "1000000000000.00", "2026-12-18", "x")).andExpect(status().isBadRequest());
        replace(auth, id, json(food, "10", "+10000-01-01", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("transactionDate"));
        replace(auth, id, "{}").andExpect(status().isBadRequest());

        assertThat(row(id).get("amount")).isEqualTo(new BigDecimal("100.00"));
        assertThat(row(id).get("note")).isEqualTo("Keep me");
        assertThat(row(id).get("transaction_date").toString()).isEqualTo("2026-12-17");
    }

    @Test
    void aTransactionCanBeEditedInPlaceAfterItsCategoryIsArchivedButCannotMoveIntoAnArchivedOne() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long shopping = categoryId("rani@example.com", "Shopping");
        long id = add(auth, food, "100", "2026-12-17", "Before");
        jdbc.update("UPDATE categories SET archived = 1 WHERE id IN (?, ?)", food, shopping);

        replace(auth, id, json(food, "150", "2026-12-17", "After"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(food))
                .andExpect(jsonPath("$.note").value("After"));

        replace(auth, id, json(shopping, "150", "2026-12-17", "After"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("categoryId"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("is archived; choose an active category"));
        assertThat(row(id).get("category_id")).isEqualTo(food);
    }

    @Test
    void aPutIntoAnotherUsersCategoryIs404AndChangesNothing() throws Exception {
        String rani = signUp("rani@example.com");
        signUp("budi@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long budisFood = categoryId("budi@example.com", "Food and drink");
        long id = add(rani, food, "100", "2026-12-17", "Mine");

        replace(rani, id, json(budisFood, "999", "2026-12-17", "Stolen category"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Category not found"));

        assertThat(row(id).get("category_id")).isEqualTo(food);
        assertThat(row(id).get("note")).isEqualTo("Mine");
    }

    // ----------------------------------------------------------------------------------------- TC-12

    @Test
    void tc12_deleteRemovesTheRowAndNothingElseAndASecondDeleteIs404() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long id = add(auth, food, "100", "2026-12-17", "Gone soon");
        long other = add(auth, food, "200", "2026-12-18", "Stays");

        mvc.perform(delete("/api/v1/transactions/" + id).header("Authorization", auth))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(countRows()).isEqualTo(1);
        assertThat(row(other).get("note")).isEqualTo("Stays");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM categories WHERE id = ?", Long.class, food)).isEqualTo(1);
        mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/transactions/" + id).header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/transactions").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(other));
    }

    // ----------------------------------------------------------------------------------------- TC-13

    @Test
    void tc13_anotherUsersTransactionAnswers404ToGetPutAndDeleteAndIsNeverChanged() throws Exception {
        String rani = signUp("rani@example.com");
        String budi = signUp("budi@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long budisFood = categoryId("budi@example.com", "Food and drink");
        long id = add(rani, food, "100", "2026-12-17", "Rani's lunch");

        mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", budi))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transaction not found"));
        replace(budi, id, json(budisFood, "1", "2026-12-18", "Budi was here"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transaction not found"));
        mvc.perform(delete("/api/v1/transactions/" + id).header("Authorization", budi))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transaction not found"));

        assertThat(countRows()).isEqualTo(1);
        assertThat(row(id).get("note")).isEqualTo("Rani's lunch");
        assertThat(row(id).get("amount")).isEqualTo(new BigDecimal("100.00"));
        // Rani still sees it.
        mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", rani))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value("Rani's lunch"));
    }

    @Test
    void aTransactionThatDoesNotExistAnswersExactlyLikeSomeoneElses() throws Exception {
        String rani = signUp("rani@example.com");
        String budi = signUp("budi@example.com");
        long id = add(rani, categoryId("rani@example.com", "Food and drink"), "100", "2026-12-17", null);

        String someoneElses = mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", budi))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String missing = mvc.perform(get("/api/v1/transactions/" + (id + 1000)).header("Authorization", budi))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();

        assertThat(mapper.readTree(someoneElses).get("message")).isEqualTo(mapper.readTree(missing).get("message"));
        assertThat(mapper.readTree(someoneElses).get("error")).isEqualTo(mapper.readTree(missing).get("error"));
    }

    @Test
    void getReadsOneOfTheCallersOwnTransactions() throws Exception {
        String auth = signUp("rani@example.com");
        long salary = categoryId("rani@example.com", "Salary");
        long id = add(auth, salary, "8500000", "2026-12-01", "December pay");

        mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.type").value("INCOME"))
                .andExpect(jsonPath("$.categoryName").value("Salary"))
                .andExpect(jsonPath("$.amount").value(8500000.00))
                .andExpect(jsonPath("$.transactionDate").value("2026-12-01"));
    }

    @Test
    void anIdThatIsNotANumberOrIsTooBigIsA400NotAServerError() throws Exception {
        String auth = signUp("rani@example.com");

        for (String id : new String[] {"abc", "1.5", "99999999999999999999", "-1x"}) {
            mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", auth))
                    .andExpect(status().isBadRequest());
            mvc.perform(delete("/api/v1/transactions/" + id).header("Authorization", auth))
                    .andExpect(status().isBadRequest());
        }
        // A well-formed but unknown ID, including zero and a negative number, is simply not found.
        mvc.perform(get("/api/v1/transactions/0").header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/transactions/-5").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    @Test
    void noTokenAndAnExpiredTokenAnswer401OnTheEndpointsForOneTransaction() throws Exception {
        String auth = signUp("rani@example.com");
        long id = add(auth, categoryId("rani@example.com", "Food and drink"), "100", "2026-12-17", null);

        mvc.perform(get("/api/v1/transactions/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/transactions/" + id).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/transactions/" + id)).andExpect(status().isUnauthorized());
        assertThat(countRows()).isEqualTo(1);
    }
}
