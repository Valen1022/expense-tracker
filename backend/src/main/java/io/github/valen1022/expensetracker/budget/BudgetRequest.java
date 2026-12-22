package io.github.valen1022.expensetracker.budget;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** The body of PUT. The amount follows the same rules as a transaction's. */
public record BudgetRequest(
        @NotNull(message = "must not be null")
        @DecimalMin(value = "0", inclusive = false, message = "must be greater than 0")
        @DecimalMax(value = "999999999999.99", message = "must be at most 999999999999.99")
        @Digits(integer = 15, fraction = 2, message = "must have at most 2 decimal places")
        BigDecimal amount) {

    public BudgetRequest {
        if (amount != null && amount.scale() > 2) {
            amount = amount.stripTrailingZeros();
        }
    }
}
