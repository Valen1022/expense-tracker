package io.github.valen1022.expensetracker.budget;

import java.math.BigDecimal;

/** How far a month's spending is into its budget: amber from 80%, red from 100%. */
public enum BudgetStatus {
    OK,
    WARNING,
    OVER;

    /** Compares the exact amounts, so 79.999% is never rounded up into a warning. */
    static BudgetStatus of(BigDecimal spent, BigDecimal amount) {
        if (spent.compareTo(amount) >= 0) {
            return OVER;
        }
        if (spent.multiply(BigDecimal.valueOf(100)).compareTo(amount.multiply(BigDecimal.valueOf(80))) >= 0) {
            return WARNING;
        }
        return OK;
    }
}
