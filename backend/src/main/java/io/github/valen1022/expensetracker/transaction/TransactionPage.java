package io.github.valen1022.expensetracker.transaction;

import java.math.BigDecimal;
import java.util.List;

/**
 * One page of transactions. {@code page} starts at 1. {@code totalAmount} is the plain sum of the
 * amounts of every row in the result, not only this page, so income and expense are added together.
 */
public record TransactionPage(
        List<TransactionResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        BigDecimal totalAmount) {
}
