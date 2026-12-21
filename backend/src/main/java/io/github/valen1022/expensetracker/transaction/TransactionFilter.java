package io.github.valen1022.expensetracker.transaction;

import io.github.valen1022.expensetracker.category.CategoryType;
import java.time.LocalDate;

/**
 * What a list request narrows the caller's transactions down to. Every part is optional and a null
 * part does not filter. {@code from} and {@code to} both count, so a one-day range is the same date twice.
 */
public record TransactionFilter(LocalDate from, LocalDate to, Long categoryId, CategoryType type, String q) {

    public static TransactionFilter none() {
        return new TransactionFilter(null, null, null, null, null);
    }
}
