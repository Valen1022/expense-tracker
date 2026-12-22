package io.github.valen1022.expensetracker.summary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** TC-19 to TC-23 from the dossier, TC-11's summary half and TC-24's timing, against a real MySQL. */
class SummaryIntegrationTest extends IntegrationTestBase {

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

    private long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private long categoryId(String email, String name) {
        return jdbc.queryForObject(
                "SELECT id FROM categories WHERE user_id = ? AND name = ?", Long.class, userId(email), name);
    }

    /** Inserts straight into the table; these tests need exact dates and many rows. */
    private void insert(String email, String category, String amount, String date) {
        jdbc.update(
                "INSERT INTO transactions (user_id, category_id, amount, transaction_date, note) VALUES (?, ?, ?, ?, ?)",
                userId(email), categoryId(email, category), new BigDecimal(amount), LocalDate.parse(date), "n");
    }

    private MvcResult summaryResult(String auth, String month) throws Exception {
        return mvc.perform(get("/api/v1/summary/monthly").param("month", month).header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
    }

    /** Amounts are read as BigDecimal, so "100.00" keeps its two decimals instead of turning into 100.0. */
    private JsonNode summary(String auth, String month) throws Exception {
        return mapper.copy()
                .setNodeFactory(JsonNodeFactory.withExactBigDecimals(true))
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readTree(summaryResult(auth, month).getResponse().getContentAsString());
    }

    private static BigDecimal amount(JsonNode node, String field) {
        return node.get(field).decimalValue();
    }

    private static BigDecimal dayExpense(JsonNode summary, String date) {
        for (JsonNode day : summary.get("daily")) {
            if (day.get("date").asText().equals(date)) {
                return day.get("expense").decimalValue();
            }
        }
        throw new AssertionError("no entry for " + date);
    }

    // ------------------------------------------------------------------------------------ TC-19

    @Test
    void aTransactionOnTheLastDayOfNovemberAndOneOnTheFirstOfDecemberLandInTheirOwnMonths() throws Exception {
        String auth = signUp("tc19@example.com");
        insert("tc19@example.com", "Food and drink", "10000.00", "2026-11-30");
        insert("tc19@example.com", "Food and drink", "20000.00", "2026-12-01");

        JsonNode november = summary(auth, "2026-11");
        JsonNode december = summary(auth, "2026-12");

        assertThat(amount(november, "totalExpense")).isEqualByComparingTo("10000");
        assertThat(dayExpense(november, "2026-11-30")).isEqualByComparingTo("10000");
        assertThat(amount(december, "totalExpense")).isEqualByComparingTo("20000");
        assertThat(dayExpense(december, "2026-12-01")).isEqualByComparingTo("20000");
    }

    @Test
    void everyMonthEndIsInItsOwnMonthIncludingTheLeapDayAndTheEndOfTheYear() throws Exception {
        String auth = signUp("ends@example.com");
        String[][] days = {
            {"2026-01-31", "2026-01"}, {"2026-02-01", "2026-02"}, {"2026-02-28", "2026-02"}, {"2026-03-01", "2026-03"},
            {"2028-02-29", "2028-02"}, {"2028-03-01", "2028-03"}, {"2026-12-31", "2026-12"}, {"2027-01-01", "2027-01"},
            {"2000-01-01", "2000-01"}, {"2099-12-31", "2099-12"},
        };
        for (String[] day : days) {
            insert("ends@example.com", "Transport", "1000.00", day[0]);
        }

        for (String month : Arrays.stream(days).map(d -> d[1]).distinct().toList()) {
            long expected = Arrays.stream(days).filter(d -> d[1].equals(month)).count();
            assertThat(amount(summary(auth, month), "totalExpense")).as(month).isEqualByComparingTo(String.valueOf(expected * 1000));
        }
        // February 2026 holds the 1st and the 28th, and nothing of January 31 or March 1.
        assertThat(amount(summary(auth, "2026-02"), "totalExpense")).isEqualByComparingTo("2000");
    }

    // ------------------------------------------------------------------------------------ TC-20

    @Test
    void aMonthWithNoTransactionsIsAllZerosAndStillListsEveryDay() throws Exception {
        String auth = signUp("empty@example.com");

        MvcResult result = summaryResult(auth, "2026-12");
        String json = result.getResponse().getContentAsString();
        JsonNode summary = summary(auth, "2026-12");

        assertThat(json).contains("\"totalIncome\":0.00", "\"totalExpense\":0.00", "\"balance\":0.00");
        assertThat(summary.get("byCategory")).isEmpty();
        assertThat(summary.get("daily")).hasSize(31);
        summary.get("daily").forEach(day -> assertThat(day.get("expense").decimalValue()).isEqualByComparingTo("0"));
    }

    @Test
    void aMonthWithOnlyIncomeHasNoCategoriesToShareOut() throws Exception {
        String auth = signUp("income@example.com");
        insert("income@example.com", "Salary", "8500000.00", "2026-12-01");

        JsonNode summary = summary(auth, "2026-12");

        assertThat(amount(summary, "totalIncome")).isEqualByComparingTo("8500000");
        assertThat(amount(summary, "totalExpense")).isEqualByComparingTo("0");
        assertThat(amount(summary, "balance")).isEqualByComparingTo("8500000");
        assertThat(summary.get("byCategory")).isEmpty();
        assertThat(summary.get("daily")).hasSize(31);
        // Income is not an expense, so it does not show up in the daily expense either.
        assertThat(dayExpense(summary, "2026-12-01")).isEqualByComparingTo("0");
    }

    @Test
    void aMonthWithOnlyExpensesHasANegativeBalance() throws Exception {
        String auth = signUp("spent@example.com");
        insert("spent@example.com", "Shopping", "250000.50", "2026-12-10");

        JsonNode summary = summary(auth, "2026-12");

        assertThat(amount(summary, "balance")).isEqualByComparingTo("-250000.50");
        assertThat(mapper.writeValueAsString(summary.get("balance"))).isEqualTo("-250000.50");
    }

    // ------------------------------------------------------------------------------------ TC-21

    @Test
    void incomeOf8500000AndExpenseOf3120000GiveABalanceOf5380000() throws Exception {
        String auth = signUp("tc21@example.com");
        insert("tc21@example.com", "Salary", "8500000.00", "2026-12-01");
        insert("tc21@example.com", "Bills and utilities", "2000000.00", "2026-12-03");
        insert("tc21@example.com", "Food and drink", "700000.00", "2026-12-05");
        insert("tc21@example.com", "Food and drink", "420000.00", "2026-12-20");

        String json = summaryResult(auth, "2026-12").getResponse().getContentAsString();

        assertThat(json).contains("\"totalIncome\":8500000.00", "\"totalExpense\":3120000.00", "\"balance\":5380000.00");
    }

    @Test
    void incomeFromSeveralCategoriesAddsUp() throws Exception {
        String auth = signUp("two-incomes@example.com");
        insert("two-incomes@example.com", "Salary", "100.00", "2026-12-01");
        insert("two-incomes@example.com", "Other income", "50.25", "2026-12-02");

        assertThat(amount(summary(auth, "2026-12"), "totalIncome")).isEqualByComparingTo("150.25");
    }

    // ------------------------------------------------------------------------------------ TC-22

    @Test
    void thePercentagesOfTheExpensesAddUpToExactlyOneHundredAndTheLargestCategoryIsFirst() throws Exception {
        String auth = signUp("tc22@example.com");
        String[][] spending = {
            {"Food and drink", "1234567.89"}, {"Transport", "333333.33"}, {"Shopping", "777777.77"}, {"Health", "10.01"},
            {"Entertainment", "333333.33"}, {"Education", "99999.99"}, {"Other expense", "3.33"},
        };
        for (int i = 0; i < spending.length; i++) {
            insert("tc22@example.com", spending[i][0], spending[i][1], "2026-12-%02d".formatted(i + 1));
        }
        insert("tc22@example.com", "Salary", "9000000.00", "2026-12-01");

        JsonNode summary = summary(auth, "2026-12");

        JsonNode shares = summary.get("byCategory");
        assertThat(shares).hasSize(7);
        BigDecimal percentTotal = BigDecimal.ZERO;
        BigDecimal previous = null;
        for (JsonNode share : shares) {
            BigDecimal share$ = share.get("amount").decimalValue();
            BigDecimal percent = share.get("percent").decimalValue();
            percentTotal = percentTotal.add(percent);
            assertThat(percent.scale()).isEqualTo(2);
            BigDecimal exact = share$.multiply(BigDecimal.valueOf(100))
                    .divide(amount(summary, "totalExpense"), 10, java.math.RoundingMode.HALF_UP);
            assertThat(percent.subtract(exact).abs()).isLessThan(new BigDecimal("0.0101"));
            if (previous != null) {
                assertThat(share$).isLessThanOrEqualTo(previous);
            }
            previous = share$;
        }
        assertThat(percentTotal).isEqualByComparingTo("100.00");
        assertThat(shares.get(0).get("name").asText()).isEqualTo("Food and drink");
        assertThat(shares.get(0).get("categoryId").asLong()).isEqualTo(categoryId("tc22@example.com", "Food and drink"));
        // The two categories with the same amount come in alphabetical order.
        assertThat(shares.get(2).get("name").asText()).isEqualTo("Entertainment");
        assertThat(shares.get(3).get("name").asText()).isEqualTo("Transport");
    }

    @Test
    void threeEqualExpensesShareOutAHundredWithoutLosingAHundredth() throws Exception {
        String auth = signUp("thirds@example.com");
        insert("thirds@example.com", "Food and drink", "10000.00", "2026-12-01");
        insert("thirds@example.com", "Transport", "10000.00", "2026-12-02");
        insert("thirds@example.com", "Shopping", "10000.00", "2026-12-03");

        JsonNode shares = summary(auth, "2026-12").get("byCategory");

        List<String> percents = new ArrayList<>();
        shares.forEach(s -> percents.add(s.get("percent").asText()));
        assertThat(percents).containsExactly("33.34", "33.33", "33.33");
        assertThat(shares.get(0).get("name").asText()).isEqualTo("Food and drink");
    }

    @Test
    void aSingleExpenseCategoryIsOneHundredPercent() throws Exception {
        String auth = signUp("single@example.com");
        insert("single@example.com", "Transport", "45000.00", "2026-12-17");

        JsonNode shares = summary(auth, "2026-12").get("byCategory");

        assertThat(shares).hasSize(1);
        assertThat(shares.get(0).get("percent").asText()).isEqualTo("100.00");
        assertThat(shares.get(0).get("amount").asText()).isEqualTo("45000.00");
    }

    @Test
    void aCategoryAppearsOnceHoweverManyTransactionsItHas() throws Exception {
        String auth = signUp("grouped@example.com");
        for (int day = 1; day <= 10; day++) {
            insert("grouped@example.com", "Food and drink", "100.00", "2026-12-%02d".formatted(day));
        }

        JsonNode shares = summary(auth, "2026-12").get("byCategory");

        assertThat(shares).hasSize(1);
        assertThat(shares.get(0).get("amount").decimalValue()).isEqualByComparingTo("1000");
    }

    @Test
    void anArchivedCategoryStillCountsAndKeepsItsName() throws Exception {
        String auth = signUp("archived@example.com");
        insert("archived@example.com", "Entertainment", "300.00", "2026-12-10");
        jdbc.update("UPDATE categories SET archived = TRUE WHERE user_id = ? AND name = 'Entertainment'", userId("archived@example.com"));

        JsonNode summary = summary(auth, "2026-12");

        assertThat(summary.get("byCategory")).hasSize(1);
        assertThat(summary.get("byCategory").get(0).get("name").asText()).isEqualTo("Entertainment");
        assertThat(amount(summary, "totalExpense")).isEqualByComparingTo("300");
    }

    @Test
    void aCategoryThatHasOnlyOtherMonthsDoesNotAppear() throws Exception {
        String auth = signUp("othermonth@example.com");
        insert("othermonth@example.com", "Health", "999.00", "2026-11-30");
        insert("othermonth@example.com", "Transport", "1.00", "2026-12-01");

        JsonNode shares = summary(auth, "2026-12").get("byCategory");

        assertThat(shares).hasSize(1);
        assertThat(shares.get(0).get("name").asText()).isEqualTo("Transport");
    }

    // ------------------------------------------------------------------------------------ TC-23

    @Test
    void aThirtyOneDayMonthHasThirtyOneDailyEntriesInOrder() throws Exception {
        String auth = signUp("tc23@example.com");
        insert("tc23@example.com", "Food and drink", "100.00", "2026-12-01");
        insert("tc23@example.com", "Transport", "50.50", "2026-12-01");
        insert("tc23@example.com", "Food and drink", "75.00", "2026-12-31");

        JsonNode daily = summary(auth, "2026-12").get("daily");

        assertThat(daily).hasSize(31);
        for (int i = 0; i < 31; i++) {
            assertThat(daily.get(i).get("date").asText()).isEqualTo("2026-12-%02d".formatted(i + 1));
        }
        assertThat(daily.get(0).get("expense").asText()).isEqualTo("150.50");
        assertThat(daily.get(30).get("expense").asText()).isEqualTo("75.00");
        assertThat(daily.get(15).get("expense").asText()).isEqualTo("0.00");
    }

    @Test
    void shortMonthsHaveTheirOwnNumberOfDays() throws Exception {
        String auth = signUp("days@example.com");

        assertThat(summary(auth, "2026-02").get("daily")).hasSize(28);
        assertThat(summary(auth, "2028-02").get("daily")).hasSize(29);
        assertThat(summary(auth, "2026-04").get("daily")).hasSize(30);
        assertThat(summary(auth, "2100-02".replace("2100", "2099")).get("daily")).hasSize(28);
    }

    @Test
    void incomeNeverCountsAsAnExpenseOfTheDay() throws Exception {
        String auth = signUp("mixed-day@example.com");
        insert("mixed-day@example.com", "Salary", "5000.00", "2026-12-15");
        insert("mixed-day@example.com", "Transport", "20.00", "2026-12-15");

        assertThat(dayExpense(summary(auth, "2026-12"), "2026-12-15")).isEqualByComparingTo("20");
    }

    // ------------------------------------------------------------------------------------ TC-11

    @Test
    void editingTheAmountAndTheMonthOfATransactionUpdatesTheTotalsOfBothMonths() throws Exception {
        String auth = signUp("tc11@example.com");
        long food = categoryId("tc11@example.com", "Food and drink");
        MvcResult created = mvc.perform(post("/api/v1/transactions")
                        .header("Authorization", auth)
                        .contentType(APPLICATION_JSON)
                        .content("{\"categoryId\":%d,\"amount\":100000,\"transactionDate\":\"2026-12-05\",\"note\":\"Lunch\"}".formatted(food)))
                .andExpect(status().isCreated())
                .andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        insert("tc11@example.com", "Food and drink", "40000.00", "2026-11-10");
        assertThat(amount(summary(auth, "2026-12"), "totalExpense")).isEqualByComparingTo("100000");
        assertThat(amount(summary(auth, "2026-11"), "totalExpense")).isEqualByComparingTo("40000");

        mvc.perform(put("/api/v1/transactions/" + id)
                        .header("Authorization", auth)
                        .contentType(APPLICATION_JSON)
                        .content("{\"categoryId\":%d,\"amount\":250000.50,\"transactionDate\":\"2026-11-15\",\"note\":\"Lunch\"}".formatted(food)))
                .andExpect(status().isOk());

        JsonNode december = summary(auth, "2026-12");
        JsonNode november = summary(auth, "2026-11");
        assertThat(amount(december, "totalExpense")).isEqualByComparingTo("0");
        assertThat(december.get("byCategory")).isEmpty();
        assertThat(amount(november, "totalExpense")).isEqualByComparingTo("290000.50");
        assertThat(dayExpense(november, "2026-11-15")).isEqualByComparingTo("250000.50");
    }

    @Test
    void deletingATransactionTakesItOutOfTheSummary() throws Exception {
        String auth = signUp("deleted@example.com");
        insert("deleted@example.com", "Transport", "500.00", "2026-12-05");
        long id = jdbc.queryForObject("SELECT id FROM transactions WHERE user_id = ?", Long.class, userId("deleted@example.com"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/transactions/" + id)
                        .header("Authorization", auth))
                .andExpect(status().isNoContent());

        assertThat(amount(summary(auth, "2026-12"), "totalExpense")).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------------------------------- ownership

    @Test
    void aUserNeverSeesTheMoneyOfSomeoneElse() throws Exception {
        String mine = signUp("mine@example.com");
        signUp("theirs@example.com");
        insert("mine@example.com", "Food and drink", "100.00", "2026-12-05");
        insert("theirs@example.com", "Food and drink", "999999.00", "2026-12-05");
        insert("theirs@example.com", "Salary", "888888.00", "2026-12-05");

        JsonNode summary = summary(mine, "2026-12");

        assertThat(amount(summary, "totalExpense")).isEqualByComparingTo("100");
        assertThat(amount(summary, "totalIncome")).isEqualByComparingTo("0");
        assertThat(summary.get("byCategory")).hasSize(1);
        assertThat(summary.get("byCategory").get(0).get("categoryId").asLong())
                .isEqualTo(categoryId("mine@example.com", "Food and drink"));
        assertThat(dayExpense(summary, "2026-12-05")).isEqualByComparingTo("100");
    }

    @Test
    void aUserIdInTheRequestIsIgnored() throws Exception {
        String mine = signUp("mine2@example.com");
        signUp("theirs2@example.com");
        insert("theirs2@example.com", "Food and drink", "777.00", "2026-12-05");

        MvcResult result = mvc.perform(get("/api/v1/summary/monthly")
                        .param("month", "2026-12")
                        .param("userId", String.valueOf(userId("theirs2@example.com")))
                        .header("Authorization", mine))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(mapper.readTree(result.getResponse().getContentAsString()).get("totalExpense").decimalValue())
                .isEqualByComparingTo("0");
    }

    @Test
    void needsAToken() throws Exception {
        mvc.perform(get("/api/v1/summary/monthly").param("month", "2026-12")).andExpect(status().isUnauthorized());
    }

    // -------------------------------------------------------------------------------- validation

    @Test
    void aBadOrMissingMonthIsA400NamingTheField() throws Exception {
        String auth = signUp("bad@example.com");
        String[] bad = {
            "2026-13", "2026-00", "2026-1", "26-12", "2026-12-01", "2026", "abc", "1999-12", "2100-01", "%202026-12", "2026-12%20",
            "+2026-12", "%D9%A2%D9%A0%D9%A2%D9%A6-%D9%A1%D9%A2",
        };
        for (String month : bad) {
            mvc.perform(get("/api/v1/summary/monthly?month=" + month).header("Authorization", auth))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("month"));
        }
        mvc.perform(get("/api/v1/summary/monthly").header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("month"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("is required"));
        mvc.perform(get("/api/v1/summary/monthly?month=").header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("month"));
    }

    @Test
    void theFirstAndTheLastSupportedMonthsWork() throws Exception {
        String auth = signUp("edges@example.com");

        assertThat(summary(auth, "2000-01").get("daily")).hasSize(31);
        assertThat(summary(auth, "2099-12").get("daily")).hasSize(31);
    }

    // ------------------------------------------------------------------------------------ US-10, TC-26

    @Test
    void theExpenseIsComparedWithTheMonthBefore() throws Exception {
        String auth = signUp("compare@example.com");
        insert("compare@example.com", "Shopping", "2800000.00", "2026-11-30");
        insert("compare@example.com", "Salary", "9000000.00", "2026-11-01");
        insert("compare@example.com", "Shopping", "3120000.00", "2026-12-01");

        JsonNode summary = summary(auth, "2026-12");

        assertThat(amount(summary, "previousMonthExpense")).isEqualByComparingTo("2800000");
        assertThat(amount(summary, "expenseChangePercent")).isEqualByComparingTo("11.43");
    }

    @Test
    void theChangeIsNullWhenTheMonthBeforeHasNoExpenseEvenIfItHasIncome() throws Exception {
        String auth = signUp("nobase@example.com");
        insert("nobase@example.com", "Salary", "100.00", "2026-11-15");
        insert("nobase@example.com", "Shopping", "50.00", "2026-12-15");

        JsonNode summary = summary(auth, "2026-12");

        assertThat(amount(summary, "previousMonthExpense")).isEqualByComparingTo("0");
        assertThat(summary.get("expenseChangePercent").isNull()).isTrue();
    }

    // ------------------------------------------------------------------------------------ TC-24

    @Test
    void aMonthWithAThousandTransactionsAnswersWellWithinHalfASecond() throws Exception {
        String auth = signUp("busy@example.com");
        long userId = userId("busy@example.com");
        List<Long> categories = jdbc.queryForList("SELECT id FROM categories WHERE user_id = ? ORDER BY id", Long.class, userId);
        List<Object[]> rows = new ArrayList<>();
        BigDecimal expectedExpense = BigDecimal.ZERO;
        BigDecimal expectedIncome = BigDecimal.ZERO;
        for (int i = 0; i < 1000; i++) {
            long category = categories.get(i % categories.size());
            BigDecimal amount = BigDecimal.valueOf(1000 + i * 7L, 2);
            rows.add(new Object[] {userId, category, amount, LocalDate.of(2026, 12, 1 + i % 31), "bulk"});
        }
        jdbc.batchUpdate(
                "INSERT INTO transactions (user_id, category_id, amount, transaction_date, note) VALUES (?, ?, ?, ?, ?)", rows);
        for (Object[] row : rows) {
            String type = jdbc.queryForObject("SELECT type FROM categories WHERE id = ?", String.class, row[1]);
            if (type.equals("EXPENSE")) {
                expectedExpense = expectedExpense.add((BigDecimal) row[2]);
            } else {
                expectedIncome = expectedIncome.add((BigDecimal) row[2]);
            }
        }
        summary(auth, "2026-12"); // warm-up: the first call pays for the connection and the query plan

        List<Long> millis = new ArrayList<>();
        JsonNode last = null;
        for (int call = 0; call < 20; call++) {
            long start = System.nanoTime();
            last = summary(auth, "2026-12");
            millis.add((System.nanoTime() - start) / 1_000_000);
        }
        Collections.sort(millis);
        long median = (millis.get(9) + millis.get(10)) / 2;

        assertThat(median).as("median of 20 calls in ms: %s", millis).isLessThan(500);
        assertThat(amount(last, "totalExpense")).isEqualByComparingTo(expectedExpense);
        assertThat(amount(last, "totalIncome")).isEqualByComparingTo(expectedIncome);
        BigDecimal dailySum = BigDecimal.ZERO;
        for (JsonNode day : last.get("daily")) {
            dailySum = dailySum.add(day.get("expense").decimalValue());
        }
        assertThat(dailySum).isEqualByComparingTo(expectedExpense);
    }
}
