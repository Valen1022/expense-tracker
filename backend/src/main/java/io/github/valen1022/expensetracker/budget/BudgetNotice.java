package io.github.valen1022.expensetracker.budget;

import java.math.BigDecimal;

/** Sent with a saved expense whose category has used 80% or more of its budget for that month (US-12). */
public record BudgetNotice(
        long categoryId, String categoryName, String month, BigDecimal percentUsed, BudgetStatus status) {
}
