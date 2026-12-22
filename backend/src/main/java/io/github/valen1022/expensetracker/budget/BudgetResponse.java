package io.github.valen1022.expensetracker.budget;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** A budget with what has been spent against it. {@code remaining} is negative once the budget is exceeded. */
public record BudgetResponse(
        long categoryId,
        String categoryName,
        String month,
        BigDecimal amount,
        BigDecimal spent,
        BigDecimal remaining,
        BigDecimal percentUsed,
        BudgetStatus status) {

    /** The percentage is cut, not rounded, so it never shows 80 or 100 before the status says so. */
    static BudgetResponse of(long categoryId, String categoryName, String month, BigDecimal amount, BigDecimal spent) {
        return new BudgetResponse(
                categoryId,
                categoryName,
                month,
                amount.setScale(2),
                spent.setScale(2),
                amount.subtract(spent).setScale(2),
                spent.multiply(BigDecimal.valueOf(100)).divide(amount, 2, RoundingMode.DOWN),
                BudgetStatus.of(spent, amount));
    }
}
