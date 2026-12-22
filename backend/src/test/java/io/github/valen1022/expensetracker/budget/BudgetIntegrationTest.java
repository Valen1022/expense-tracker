package io.github.valen1022.expensetracker.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** US-11: the budget endpoints against a real MySQL. */
class BudgetIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    private String signUp(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"displayName\":\"Test\",\"password\":\"12345678\"}".formatted(email)))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"12345678\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(body).get("accessToken").asText();
    }

    private long categoryId(String email, String name) {
        return jdbc.queryForObject(
                "SELECT c.id FROM categories c JOIN users u ON u.id = c.user_id WHERE u.email = ? AND c.name = ?",
                Long.class, email, name);
    }

    private void spend(String email, String category, String amount, String date) {
        jdbc.update(
                "INSERT INTO transactions (user_id, category_id, amount, transaction_date) "
                        + "SELECT c.user_id, c.id, ?, ? FROM categories c JOIN users u ON u.id = c.user_id "
                        + "WHERE u.email = ? AND c.name = ?",
                new java.math.BigDecimal(amount), date, email, category);
    }

    private ResultActions save(String auth, String month, long category, String amount) throws Exception {
        return mvc.perform(put("/api/v1/budgets/{m}/{c}", month, category)
                .header("Authorization", auth)
                .contentType(APPLICATION_JSON)
                .content("{\"amount\":" + amount + "}"));
    }

    private ResultActions list(String auth, String month) throws Exception {
        return mvc.perform(get("/api/v1/budgets").param("month", month).header("Authorization", auth));
    }

    @Test
    void savingAgainReplacesTheAmountAndTheListShowsWhatWasSpentInThatMonthOnly() throws Exception {
        String auth = signUp("budget@example.com");
        long food = categoryId("budget@example.com", "Food and drink");
        spend("budget@example.com", "Food and drink", "800000.00", "2026-12-31");
        spend("budget@example.com", "Food and drink", "999.00", "2026-11-30");

        save(auth, "2026-12", food, "500000").andExpect(status().isOk());
        save(auth, "2026-12", food, "1000000").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WARNING"));

        list(auth, "2026-12").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].categoryName").value("Food and drink"))
                .andExpect(jsonPath("$[0].amount").value(1000000.0))
                .andExpect(jsonPath("$[0].spent").value(800000.0))
                .andExpect(jsonPath("$[0].remaining").value(200000.0))
                .andExpect(jsonPath("$[0].percentUsed").value(80.0));
        list(auth, "2026-11").andExpect(jsonPath("$.length()").value(0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM budgets", Long.class)).isEqualTo(1);
    }

    @Test
    void refusesAnIncomeCategoryABadAmountAndABadMonth() throws Exception {
        String auth = signUp("rules@example.com");
        long salary = categoryId("rules@example.com", "Salary");
        long food = categoryId("rules@example.com", "Food and drink");

        save(auth, "2026-12", salary, "100").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("categoryId"));
        save(auth, "2026-12", food, "0").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
        save(auth, "2026-12", food, "1.001").andExpect(status().isBadRequest());
        save(auth, "2026-13", food, "100").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("month"));
    }

    @Test
    void anArchivedCategoryKeepsItsBudgetButGetsNoNewOne() throws Exception {
        String auth = signUp("old@example.com");
        long food = categoryId("old@example.com", "Food and drink");
        save(auth, "2026-12", food, "100").andExpect(status().isOk());
        jdbc.update("UPDATE categories SET archived = TRUE WHERE id = ?", food);

        save(auth, "2026-12", food, "200").andExpect(status().isOk());
        save(auth, "2027-01", food, "200").andExpect(status().isBadRequest());
    }

    @Test
    void removingABudgetWorksOnce() throws Exception {
        String auth = signUp("remove@example.com");
        long food = categoryId("remove@example.com", "Food and drink");
        save(auth, "2026-12", food, "100").andExpect(status().isOk());

        mvc.perform(delete("/api/v1/budgets/2026-12/{c}", food).header("Authorization", auth))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/budgets/2026-12/{c}", food).header("Authorization", auth))
                .andExpect(status().isNotFound());
    }

    @Test
    void anotherUserSeesNothingAndCannotTouchTheBudget() throws Exception {
        String owner = signUp("owner@example.com");
        String other = signUp("other@example.com");
        long food = categoryId("owner@example.com", "Food and drink");
        save(owner, "2026-12", food, "100").andExpect(status().isOk());

        list(other, "2026-12").andExpect(jsonPath("$.length()").value(0));
        save(other, "2026-12", food, "999").andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/budgets/2026-12/{c}", food).header("Authorization", other))
                .andExpect(status().isNotFound());
        list(owner, "2026-12").andExpect(jsonPath("$[0].amount").value(100.0));
    }

    @Test
    void needsAToken() throws Exception {
        mvc.perform(get("/api/v1/budgets").param("month", "2026-12")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/budgets/2026-12/1").contentType(APPLICATION_JSON).content("{\"amount\":1}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/budgets/2026-12/1")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------------------------ US-12, TC-27

    private ResultActions add(String auth, long category, String amount) throws Exception {
        return mvc.perform(post("/api/v1/transactions")
                .header("Authorization", auth)
                .contentType(APPLICATION_JSON)
                .content("{\"categoryId\":%d,\"amount\":%s,\"transactionDate\":\"2026-12-10\"}".formatted(category, amount)));
    }

    @Test
    void theNoticeAppearsOnTheSaveThatReachesEightyPercentAndTurnsOverAtOneHundred() throws Exception {
        String auth = signUp("notice@example.com");
        long food = categoryId("notice@example.com", "Food and drink");
        save(auth, "2026-12", food, "1000000").andExpect(status().isOk());

        add(auth, food, "799999").andExpect(status().isCreated())
                .andExpect(jsonPath("$.budgetNotice").doesNotExist());
        add(auth, food, "1").andExpect(status().isCreated())
                .andExpect(jsonPath("$.budgetNotice.categoryName").value("Food and drink"))
                .andExpect(jsonPath("$.budgetNotice.percentUsed").value(80.0))
                .andExpect(jsonPath("$.budgetNotice.status").value("WARNING"));
        add(auth, food, "200000").andExpect(status().isCreated())
                .andExpect(jsonPath("$.budgetNotice.status").value("OVER"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Long.class)).isEqualTo(3);
    }

    @Test
    void thereIsNoNoticeWithoutABudget() throws Exception {
        String auth = signUp("free@example.com");
        add(auth, categoryId("free@example.com", "Food and drink"), "999999999")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.budgetNotice").doesNotExist());
    }
}
