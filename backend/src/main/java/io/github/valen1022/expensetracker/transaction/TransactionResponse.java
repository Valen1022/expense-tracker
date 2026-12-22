package io.github.valen1022.expensetracker.transaction;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.valen1022.expensetracker.budget.BudgetNotice;
import io.github.valen1022.expensetracker.category.CategoryType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record TransactionResponse(
        Long id,
        Long categoryId,
        String categoryName,
        CategoryType type,
        BigDecimal amount,
        LocalDate transactionDate,
        String note,
        Instant createdAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) BudgetNotice budgetNotice) {

    /** Without a notice: every answer except the one to a save that reaches 80% of a budget. */
    public TransactionResponse(
            Long id,
            Long categoryId,
            String categoryName,
            CategoryType type,
            BigDecimal amount,
            LocalDate transactionDate,
            String note,
            Instant createdAt) {
        this(id, categoryId, categoryName, type, amount, transactionDate, note, createdAt, null);
    }

    public TransactionResponse withBudgetNotice(BudgetNotice notice) {
        return new TransactionResponse(
                id, categoryId, categoryName, type, amount, transactionDate, note, createdAt, notice);
    }

    /** Call it inside the transaction that loaded the entity: the category is fetched lazily. */
    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getCategory().getId(),
                transaction.getCategory().getName(),
                transaction.getCategory().getType(),
                transaction.getAmount(),
                transaction.getTransactionDate(),
                transaction.getNote(),
                transaction.getCreatedAt());
    }
}
