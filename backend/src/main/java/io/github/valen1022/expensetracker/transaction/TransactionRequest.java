package io.github.valen1022.expensetracker.transaction;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** The body of POST and PUT. The same rules apply to both. */
public record TransactionRequest(
        @NotNull(message = "must not be null")
        Long categoryId,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0", inclusive = false, message = "must be greater than 0")
        @DecimalMax(value = "999999999999.99", message = "must be at most 999999999999.99")
        @Digits(integer = 15, fraction = 2, message = "must have at most 2 decimal places")
        BigDecimal amount,

        @NotNull(message = "must not be null")
        @SupportedDate
        LocalDate transactionDate,

        @Size(max = 255, message = "must be at most 255 characters")
        String note) {

    /**
     * Normalise before validation so the rules and the stored value see the same thing: "10.100" is
     * 10.10 and has two decimals, and a blank note is no note.
     */
    public TransactionRequest {
        if (amount != null && amount.scale() > 2) {
            amount = amount.stripTrailingZeros();
        }
        if (note != null) {
            note = note.trim();
            if (note.isEmpty()) {
                note = null;
            }
        }
    }
}
