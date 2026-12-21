package io.github.valen1022.expensetracker.transaction;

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
        Instant createdAt) {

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
