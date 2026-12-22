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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** TC-14 and TC-15 from the dossier, plus the edges of every filter: ranges, search characters, sorting, ownership. */
class TransactionFilterIntegrationTest extends IntegrationTestBase {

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

    /** Inserts straight into the table; the filter tests need many rows with exact dates and notes. */
    private void insert(String email, long categoryId, String amount, String date, String note) {
        jdbc.update(
                "INSERT INTO transactions (user_id, category_id, amount, transaction_date, note) VALUES (?, ?, ?, ?, ?)",
                userId(email), categoryId, new BigDecimal(amount), LocalDate.parse(date), note);
    }

    private MockHttpServletRequestBuilder listRequest(String auth, String... keyValues) {
        MockHttpServletRequestBuilder request = get("/api/v1/transactions").header("Authorization", auth);
        for (int i = 0; i < keyValues.length; i += 2) {
            request.param(keyValues[i], keyValues[i + 1]);
        }
        return request;
    }

    private JsonNode list(String auth, String... keyValues) throws Exception {
        MvcResult result = mvc.perform(listRequest(auth, keyValues)).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private static List<String> notes(JsonNode page) {
        List<String> notes = new ArrayList<>();
        page.get("content").forEach(row -> notes.add(row.get("note").asText()));
        return notes;
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("content").forEach(row -> ids.add(row.get("id").asLong()));
        return ids;
    }

    // ----------------------------------------------------------------------------------------- TC-14

    @Test
    void tc14_filterByCategoryAndDateRangeGivesTheRightRowsCountsAndTotal() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long transport = categoryId("rani@example.com", "Transport");
        // 45 rows, one per day from 2026-11-01; even positions are food, odd ones transport; amounts 1,000 to 45,000.
        LocalDate start = LocalDate.parse("2026-11-01");
        List<Integer> expected = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            insert("rani@example.com", i % 2 == 0 ? food : transport, String.valueOf((i + 1) * 1000),
                    start.plusDays(i).toString(), "Row " + i);
            if (i % 2 == 0 && i >= 4) {
                expected.add(i);
            }
        }
        // Food rows from 2026-11-05 (position 4) to the last day: positions 4, 6, ..., 44 are 21 rows.
        BigDecimal expectedTotal = expected.stream().map(i -> new BigDecimal((i + 1) * 1000)).reduce(BigDecimal.ZERO, BigDecimal::add);

        JsonNode first = list(auth, "categoryId", String.valueOf(food), "from", "2026-11-05", "to", "2026-12-15", "page", "1", "size", "20");
        JsonNode second = list(auth, "categoryId", String.valueOf(food), "from", "2026-11-05", "to", "2026-12-15", "page", "2", "size", "20");

        assertThat(first.get("totalElements").asLong()).isEqualTo(21);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.get("content")).hasSize(20);
        assertThat(second.get("content")).hasSize(1);
        assertThat(first.get("totalAmount").decimalValue()).isEqualByComparingTo(expectedTotal);
        // The total covers the whole filtered result, not only the page, and matches SQL on the same filter.
        assertThat(second.get("totalAmount").decimalValue()).isEqualByComparingTo(expectedTotal);
        BigDecimal sqlTotal = jdbc.queryForObject(
                "SELECT SUM(amount) FROM transactions WHERE category_id = ? AND transaction_date BETWEEN '2026-11-05' AND '2026-12-15'",
                BigDecimal.class, food);
        assertThat(first.get("totalAmount").decimalValue()).isEqualByComparingTo(sqlTotal);
        // Newest first: the first row is position 44, the last row of page 2 is position 4.
        assertThat(notes(first).get(0)).isEqualTo("Row 44");
        assertThat(notes(second)).containsExactly("Row 4");
        assertThat(first.get("content")).allSatisfy(row -> assertThat(row.get("categoryId").asLong()).isEqualTo(food));
    }

    // ----------------------------------------------------------------------------------------- TC-15

    @Test
    void tc15_searchFindsLunchAndLUNCHAndLunchInTheMiddleOfAWord() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "45000", "2026-12-10", "Lunch with team");
        insert("rani@example.com", food, "20000", "2026-12-11", "LUNCH");
        insert("rani@example.com", food, "30000", "2026-12-12", "team brunch and lunchbox");
        insert("rani@example.com", food, "50000", "2026-12-13", "Dinner");

        for (String word : new String[] {"lunch", "LUNCH", "Lunch", "unch", "  lunch  "}) {
            JsonNode page = list(auth, "q", word);
            assertThat(notes(page)).as("q = '%s'", word)
                    .containsExactly("team brunch and lunchbox", "LUNCH", "Lunch with team");
            assertThat(page.get("totalAmount").decimalValue()).isEqualByComparingTo("95000");
        }
        assertThat(notes(list(auth, "q", "dinner"))).containsExactly("Dinner");
        assertThat(list(auth, "q", "sushi").get("totalElements").asLong()).isZero();
    }

    @Test
    void searchTreatsPercentUnderscoreExclamationAndBackslashAsPlainCharacters() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1000", "2026-12-01", "Discount 100% off");
        insert("rani@example.com", food, "1000", "2026-12-02", "Sale 50 off");
        insert("rani@example.com", food, "1000", "2026-12-03", "file_name");
        insert("rani@example.com", food, "1000", "2026-12-04", "fileXname");
        insert("rani@example.com", food, "1000", "2026-12-05", "Wow!");
        insert("rani@example.com", food, "1000", "2026-12-06", "Wow");
        insert("rani@example.com", food, "1000", "2026-12-07", "c:\\temp");
        insert("rani@example.com", food, "1000", "2026-12-08", "c:/temp");

        assertThat(notes(list(auth, "q", "100%"))).containsExactly("Discount 100% off");
        assertThat(notes(list(auth, "q", "%"))).containsExactly("Discount 100% off");
        assertThat(notes(list(auth, "q", "_"))).containsExactly("file_name");
        assertThat(notes(list(auth, "q", "file_name"))).containsExactly("file_name");
        assertThat(notes(list(auth, "q", "!"))).containsExactly("Wow!");
        assertThat(notes(list(auth, "q", "wow"))).containsExactly("Wow", "Wow!");
        assertThat(notes(list(auth, "q", "c:\\temp"))).containsExactly("c:\\temp");
        // A word that is only wildcard characters must not match every row.
        assertThat(list(auth, "q", "%%").get("totalElements").asLong()).isZero();
    }

    @Test
    void aTransactionWithoutANoteNeverMatchesASearchButStillShowsWithoutOne() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1000", "2026-12-01", null);
        insert("rani@example.com", food, "1000", "2026-12-02", "Lunch");

        assertThat(notes(list(auth, "q", "lunch"))).containsExactly("Lunch");
        assertThat(list(auth).get("totalElements").asLong()).isEqualTo(2);
    }

    @Test
    void aBlankSearchAndEmptyFilterValuesMeanNoFilter() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1000", "2026-12-01", "a");
        insert("rani@example.com", food, "2000", "2026-12-02", "b");

        assertThat(list(auth, "q", "   ").get("totalElements").asLong()).isEqualTo(2);
        assertThat(list(auth, "q", "", "from", "", "to", "", "type", "", "categoryId", "", "sort", "")
                        .get("totalElements").asLong())
                .isEqualTo(2);
    }

    // ------------------------------------------------------------------------------------- type, category

    @Test
    void theTypeFilterSeparatesIncomeFromExpenseAndTheTotalIsThePlainSum() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long salary = categoryId("rani@example.com", "Salary");
        insert("rani@example.com", food, "45000", "2026-12-10", "Lunch");
        insert("rani@example.com", food, "15000", "2026-12-11", "Coffee");
        insert("rani@example.com", salary, "8500000", "2026-12-01", "December pay");

        JsonNode expenses = list(auth, "type", "EXPENSE");
        JsonNode incomes = list(auth, "type", "INCOME");
        JsonNode everything = list(auth);

        assertThat(notes(expenses)).containsExactly("Coffee", "Lunch");
        assertThat(expenses.get("totalAmount").decimalValue()).isEqualByComparingTo("60000");
        assertThat(notes(incomes)).containsExactly("December pay");
        assertThat(incomes.get("totalAmount").decimalValue()).isEqualByComparingTo("8500000");
        // Mixed income and expense is added up as it is; the screen shows it only when one type is chosen.
        assertThat(everything.get("totalAmount").decimalValue()).isEqualByComparingTo("8560000");
        assertThat(list(auth, "type", "EXPENSE", "q", "pay").get("totalElements").asLong()).isZero();
    }

    @Test
    void filtersCombineAndEveryOneOfThemMustHold() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        long transport = categoryId("rani@example.com", "Transport");
        insert("rani@example.com", food, "1000", "2026-12-05", "lunch");
        insert("rani@example.com", food, "2000", "2026-11-05", "lunch");
        insert("rani@example.com", transport, "3000", "2026-12-06", "lunch ride");
        insert("rani@example.com", food, "4000", "2026-12-07", "dinner");

        JsonNode page = list(auth, "type", "EXPENSE", "categoryId", String.valueOf(food), "q", "lunch",
                "from", "2026-12-01", "to", "2026-12-31");

        assertThat(page.get("totalElements").asLong()).isEqualTo(1);
        assertThat(page.get("totalAmount").decimalValue()).isEqualByComparingTo("1000");
    }

    @Test
    void aCategoryThatDoesNotMatchTheChosenTypeGivesAnEmptyPage() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1000", "2026-12-05", "lunch");

        JsonNode page = list(auth, "type", "INCOME", "categoryId", String.valueOf(food));

        assertThat(page.get("totalElements").asLong()).isZero();
    }

    @Test
    void anArchivedCategoryStillFiltersItsOldTransactions() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1000", "2026-12-05", "old lunch");
        jdbc.update("UPDATE categories SET archived = TRUE WHERE id = ?", food);

        assertThat(notes(list(auth, "categoryId", String.valueOf(food)))).containsExactly("old lunch");
    }

    // ------------------------------------------------------------------------------------- date range

    @Test
    void theDateRangeCountsBothEndDaysAndEitherEndMayBeOpen() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1", "2026-11-30", "nov 30");
        insert("rani@example.com", food, "2", "2026-12-01", "dec 1");
        insert("rani@example.com", food, "3", "2026-12-31", "dec 31");
        insert("rani@example.com", food, "4", "2027-01-01", "jan 1");

        assertThat(notes(list(auth, "from", "2026-12-01", "to", "2026-12-31"))).containsExactly("dec 31", "dec 1");
        assertThat(notes(list(auth, "from", "2026-12-31"))).containsExactly("jan 1", "dec 31");
        assertThat(notes(list(auth, "to", "2026-12-01"))).containsExactly("dec 1", "nov 30");
        assertThat(notes(list(auth, "from", "2026-12-01", "to", "2026-12-01"))).containsExactly("dec 1");
    }

    // ----------------------------------------------------------------------------------------- sorting

    @Test
    void sortingByAmountOrDateWorksBothWaysAndTiesKeepAStableOrder() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "50", "2026-12-03", "a");
        insert("rani@example.com", food, "10", "2026-12-01", "b");
        insert("rani@example.com", food, "50", "2026-12-02", "c");
        insert("rani@example.com", food, "30", "2026-12-02", "d");

        assertThat(notes(list(auth))).containsExactly("a", "d", "c", "b");
        assertThat(notes(list(auth, "sort", "transactionDate,asc"))).containsExactly("b", "c", "d", "a");
        assertThat(notes(list(auth, "sort", "amount,asc"))).containsExactly("b", "d", "a", "c");
        assertThat(notes(list(auth, "sort", "amount,desc"))).containsExactly("c", "a", "d", "b");
        assertThat(notes(list(auth, "sort", "amount"))).containsExactly("b", "d", "a", "c");
        assertThat(notes(list(auth, "sort", "createdAt,desc"))).hasSize(4);
    }

    @Test
    void pagingThroughRowsThatAllTieOnTheSortKeyShowsEveryRowExactlyOnce() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        for (int i = 0; i < 45; i++) {
            insert("rani@example.com", food, "100", "2026-12-01", "row " + i);
        }

        for (String sort : new String[] {"amount,asc", "amount,desc", "transactionDate,desc", "transactionDate,asc"}) {
            Set<Long> seen = new HashSet<>();
            List<Long> inOrder = new ArrayList<>();
            for (int page = 1; page <= 3; page++) {
                JsonNode result = list(auth, "sort", sort, "page", String.valueOf(page), "size", "20");
                inOrder.addAll(ids(result));
                seen.addAll(ids(result));
            }
            assertThat(seen).as("sort=%s", sort).hasSize(45);
            assertThat(inOrder).as("sort=%s", sort).hasSize(45);
        }
    }

    // ----------------------------------------------------------------------------------- empty, owner

    @Test
    void aFilterThatMatchesNothingIsAnEmptyPageWithAZeroTotalAndNotAnError() throws Exception {
        String auth = signUp("rani@example.com");
        long food = categoryId("rani@example.com", "Food and drink");
        insert("rani@example.com", food, "1000", "2026-12-05", "lunch");

        MvcResult result = mvc.perform(listRequest(auth, "q", "sushi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).contains("\"totalAmount\":0.00");
    }

    @Test
    void filtersNeverReachAnotherUsersRowsOrCategories() throws Exception {
        String rani = signUp("rani@example.com");
        String budi = signUp("budi@example.com");
        long raniFood = categoryId("rani@example.com", "Food and drink");
        long budiFood = categoryId("budi@example.com", "Food and drink");
        insert("rani@example.com", raniFood, "1000", "2026-12-05", "lunch rani");
        insert("budi@example.com", budiFood, "9000", "2026-12-05", "lunch budi");

        JsonNode raniSearch = list(rani, "q", "lunch");
        JsonNode raniWithBudisCategory = list(rani, "categoryId", String.valueOf(budiFood));
        JsonNode budiSearch = list(budi, "q", "lunch");

        assertThat(notes(raniSearch)).containsExactly("lunch rani");
        assertThat(raniSearch.get("totalAmount").decimalValue()).isEqualByComparingTo("1000");
        // Someone else's category is not an error that tells Rani it exists: it just matches nothing of hers.
        assertThat(raniWithBudisCategory.get("totalElements").asLong()).isZero();
        assertThat(notes(budiSearch)).containsExactly("lunch budi");
    }

    // ------------------------------------------------------------------------------------ bad values

    @Test
    void valuesThatCanNeverMatchAreA400WithAFieldErrorAndNeverAServerError() throws Exception {
        String auth = signUp("rani@example.com");
        String[][] cases = {
            {"from", "2026-12-31", "to", "2026-12-01", "from"},
            {"from", "1999-12-31", "from"},
            {"to", "2100-01-01", "to"},
            {"from", "2026-13-01", "from"},
            {"to", "+10000-01-01", "to"},
            {"q", "x".repeat(256), "q"},
            {"sort", "note", "sort"},
            {"sort", "amount,sideways", "sort"},
            {"type", "SAVINGS", "type"},
            {"categoryId", "abc", "categoryId"},
        };
        for (String[] c : cases) {
            String field = c[c.length - 1];
            String[] params = java.util.Arrays.copyOf(c, c.length - 1);
            mvc.perform(listRequest(auth, params))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(field));
        }
    }

    @Test
    void theEdgeDatesOfTheSupportedRangeAreAccepted() throws Exception {
        String auth = signUp("rani@example.com");

        assertThat(list(auth, "from", "2000-01-01", "to", "2099-12-31").get("totalElements").asLong()).isZero();
    }

    // ----------------------------------------------------------------------------------------- US-13, TC-28

    @Test
    void theExportHasTheOwnersRowsOfOneMonthNewestFirstWithEscapedNotes() throws Exception {
        String auth = signUp("export@example.com");
        signUp("stranger@example.com");
        long food = categoryId("export@example.com", "Food and drink");
        insert("export@example.com", food, "45000", "2026-12-01", "Coffee, \"large\"");
        insert("export@example.com", food, "1000.50", "2026-12-31", null);
        insert("export@example.com", food, "7", "2026-11-30", "other month");
        insert("stranger@example.com", categoryId("stranger@example.com", "Food and drink"), "9", "2026-12-15", "not mine");

        MvcResult result = mvc.perform(get("/api/v1/transactions/export").param("month", "2026-12").header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getContentType()).startsWith("text/csv");
        assertThat(result.getResponse().getHeader("Content-Disposition")).contains("transactions-2026-12.csv");
        assertThat(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).isEqualTo(
                "\uFEFFdate,type,category,amount,note\r\n"
                        + "2026-12-31,EXPENSE,Food and drink,1000.50,\r\n"
                        + "2026-12-01,EXPENSE,Food and drink,45000.00,\"Coffee, \"\"large\"\"\"\r\n");
    }

    @Test
    void theExportNeedsATokenAndAValidMonth() throws Exception {
        mvc.perform(get("/api/v1/transactions/export").param("month", "2026-12")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/transactions/export").param("month", "nope").header("Authorization", signUp("m@example.com")))
                .andExpect(status().isBadRequest());
    }
}
