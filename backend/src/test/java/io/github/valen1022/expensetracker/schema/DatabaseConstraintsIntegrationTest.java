package io.github.valen1022.expensetracker.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valen1022.expensetracker.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * NFR-05: the database refuses bad data on its own, whatever the code above it does. Every row here goes in
 * through plain SQL, around the services, and each refusal must name the constraint that stopped it, so a
 * test cannot pass because of some other error.
 */
class DatabaseConstraintsIntegrationTest extends IntegrationTestBase {

    private long userId;
    private long expenseCategoryId;

    @BeforeEach
    void aUserWithOneCategory() {
        userId = insertUser("rani@example.com");
        expenseCategoryId = insertCategory(userId, "Food and drink", "EXPENSE");
    }

    @Test
    void aValidTransactionGoesIn() {
        assertThatCode(() -> insertTransaction(userId, expenseCategoryId, "45000.00", "'2026-12-01'")).doesNotThrowAnyException();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Integer.class)).isEqualTo(1);
    }

    // Transactions

    @Test
    void anAmountOfZeroIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId, "0", "'2026-12-01'"))
                .rootCause().hasMessageContaining("chk_transactions_amount");
    }

    @Test
    void aNegativeAmountIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId, "-5", "'2026-12-01'"))
                .rootCause().hasMessageContaining("chk_transactions_amount");
    }

    @Test
    void aMissingAmountIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId, "NULL", "'2026-12-01'"))
                .rootCause().hasMessageContaining("Column 'amount' cannot be null");
    }

    @Test
    void aMissingDateIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId, "10", "NULL"))
                .rootCause().hasMessageContaining("Column 'transaction_date' cannot be null");
    }

    @Test
    void anAmountTooLargeForTheColumnIsRefusedNotClipped() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId, "99999999999999.99", "'2026-12-01'"))
                .rootCause().hasMessageContaining("Out of range value for column 'amount'");
    }

    @Test
    void aDateThatDoesNotExistIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId, "10", "'2026-02-31'"))
                .rootCause().hasMessageContaining("Incorrect date value");
    }

    @Test
    void aNoteLongerThan255CharactersIsRefusedNotCut() {
        String tooLong = "x".repeat(256);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO transactions (user_id, category_id, amount, transaction_date, note) VALUES (?, ?, 10, '2026-12-01', ?)",
                userId, expenseCategoryId, tooLong))
                .rootCause().hasMessageContaining("Data too long for column 'note'");
    }

    @Test
    void aCategoryThatDoesNotExistIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId, expenseCategoryId + 1000, "10", "'2026-12-01'"))
                .rootCause().hasMessageContaining("fk_transactions_category");
    }

    @Test
    void aUserThatDoesNotExistIsRefused() {
        assertThatThrownBy(() -> insertTransaction(userId + 1000, expenseCategoryId, "10", "'2026-12-01'"))
                .rootCause().hasMessageContaining("fk_transactions_user");
    }

    // Categories

    @Test
    void aCategoryTypeOtherThanIncomeOrExpenseIsRefused() {
        assertThatThrownBy(() -> insertCategory(userId, "Gifts", "TRANSFER"))
                .rootCause().hasMessageContaining("chk_categories_type");
    }

    @Test
    void aCategoryNameIsUniquePerUserAndTypeWhateverTheLetterCase() {
        assertThatThrownBy(() -> insertCategory(userId, "FOOD AND DRINK", "EXPENSE"))
                .rootCause().hasMessageContaining("uq_categories_user_type_name");
    }

    @Test
    void theSameNameMayBeUsedForAnotherTypeOrAnotherUser() {
        long other = insertUser("budi@example.com");

        assertThatCode(() -> {
            insertCategory(userId, "Food and drink", "INCOME");
            insertCategory(other, "Food and drink", "EXPENSE");
        }).doesNotThrowAnyException();
    }

    @Test
    void aCategoryThatHasTransactionsCannotBeDeleted() {
        insertTransaction(userId, expenseCategoryId, "10", "'2026-12-01'");

        assertThatThrownBy(() -> jdbc.update("DELETE FROM categories WHERE id = ?", expenseCategoryId))
                .rootCause().hasMessageContaining("fk_transactions_category");
    }

    // Users

    @Test
    void anEmailIsUniqueWhateverTheLetterCase() {
        assertThatThrownBy(() -> insertUser("RANI@Example.com"))
                .rootCause().hasMessageContaining("uq_users_email");
    }

    @Test
    void aUserWhoHasTransactionsCannotBeDeletedAndNothingIsLost() {
        insertTransaction(userId, expenseCategoryId, "10", "'2026-12-01'");

        // Whichever key stops it first (the user's own or the category the delete would take along), the delete is undone as a whole.
        assertThatThrownBy(() -> jdbc.update("DELETE FROM users WHERE id = ?", userId))
                .rootCause().hasMessageContaining("foreign key constraint fails");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM categories", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Integer.class)).isEqualTo(1);
    }

    @Test
    void deletingAUserWithoutTransactionsTakesTheirCategoriesAndBudgetsAlong() {
        insertBudget(userId, expenseCategoryId, "'2026-12-01'", "500000");

        jdbc.update("DELETE FROM users WHERE id = ?", userId);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM categories", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM budgets", Integer.class)).isZero();
    }

    // Budgets

    @Test
    void aBudgetOfZeroIsRefused() {
        assertThatThrownBy(() -> insertBudget(userId, expenseCategoryId, "'2026-12-01'", "0"))
                .rootCause().hasMessageContaining("chk_budgets_amount");
    }

    @Test
    void thereIsOneBudgetPerCategoryAndMonth() {
        insertBudget(userId, expenseCategoryId, "'2026-12-01'", "500000");

        assertThatThrownBy(() -> insertBudget(userId, expenseCategoryId, "'2026-12-01'", "700000"))
                .rootCause().hasMessageContaining("uq_budgets_user_category_period");
        assertThatCode(() -> insertBudget(userId, expenseCategoryId, "'2027-01-01'", "700000")).doesNotThrowAnyException();
    }

    @Test
    void aCategoryThatHasABudgetCannotBeDeleted() {
        insertBudget(userId, expenseCategoryId, "'2026-12-01'", "500000");

        assertThatThrownBy(() -> jdbc.update("DELETE FROM categories WHERE id = ?", expenseCategoryId))
                .rootCause().hasMessageContaining("fk_budgets_category");
    }

    // Helpers: amounts and dates are SQL text so a test can pass NULL or an impossible date.

    private long insertUser(String email) {
        jdbc.update("INSERT INTO users (email, password_hash, display_name) VALUES (?, 'hash', 'Rani')", email);
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private long insertCategory(long owner, String name, String type) {
        jdbc.update("INSERT INTO categories (user_id, name, type) VALUES (?, ?, ?)", owner, name, type);
        return jdbc.queryForObject("SELECT MAX(id) FROM categories", Long.class);
    }

    private void insertTransaction(long owner, long category, String amount, String date) {
        jdbc.update("INSERT INTO transactions (user_id, category_id, amount, transaction_date) VALUES ("
                + owner + ", " + category + ", " + amount + ", " + date + ")");
    }

    private void insertBudget(long owner, long category, String period, String amount) {
        jdbc.update("INSERT INTO budgets (user_id, category_id, period, amount) VALUES ("
                + owner + ", " + category + ", " + period + ", " + amount + ")");
    }
}
