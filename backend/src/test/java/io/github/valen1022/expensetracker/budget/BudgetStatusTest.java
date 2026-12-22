package io.github.valen1022.expensetracker.budget;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BudgetStatusTest {

    private static BudgetResponse budget(String spent) {
        return BudgetResponse.of(1, "Food", "2026-12", new BigDecimal("1000000.00"), new BigDecimal(spent));
    }

    @Test
    void turnsAmberAtExactlyEightyPercentAndRedAtExactlyOneHundred() {
        assertThat(budget("799999.99").status()).isEqualTo(BudgetStatus.OK);
        assertThat(budget("800000.00").status()).isEqualTo(BudgetStatus.WARNING);
        assertThat(budget("999999.99").status()).isEqualTo(BudgetStatus.WARNING);
        assertThat(budget("1000000.00").status()).isEqualTo(BudgetStatus.OVER);
        assertThat(budget("1500000.00").status()).isEqualTo(BudgetStatus.OVER);
    }

    @Test
    void cutsThePercentageSoItNeverRunsAheadOfTheStatus() {
        assertThat(budget("799999.99").percentUsed()).isEqualByComparingTo("79.99");
        assertThat(budget("999999.99").percentUsed()).isEqualByComparingTo("99.99");
    }

    @Test
    void theRemainderGoesNegativeOnceTheBudgetIsExceeded() {
        assertThat(budget("1200000.00").remaining()).isEqualByComparingTo("-200000.00");
    }
}
