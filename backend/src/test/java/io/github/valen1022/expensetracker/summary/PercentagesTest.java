package io.github.valen1022.expensetracker.summary;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PercentagesTest {

    private static List<BigDecimal> amounts(String... values) {
        return java.util.Arrays.stream(values).map(BigDecimal::new).toList();
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void oneCategoryIsAWholeHundred() {
        assertThat(Percentages.of(amounts("45000.00"))).containsExactly(new BigDecimal("100.00"));
    }

    @Test
    void nothingToShareGivesNothing() {
        assertThat(Percentages.of(List.of())).isEmpty();
    }

    @Test
    void amountsThatAddUpToZeroGiveZeros() {
        assertThat(Percentages.of(amounts("0.00", "0.00"))).containsExactly(new BigDecimal("0.00"), new BigDecimal("0.00"));
    }

    @Test
    void sharesThatDivideEvenlyAreExact() {
        assertThat(Percentages.of(amounts("750.00", "250.00"))).containsExactly(new BigDecimal("75.00"), new BigDecimal("25.00"));
    }

    @Test
    void threeEqualSharesGiveTheLeftoverHundredthToTheFirst() {
        // 33.33 each leaves 0.01, which has to go somewhere for the total to be exactly 100.00.
        List<BigDecimal> result = Percentages.of(amounts("10000.00", "10000.00", "10000.00"));

        assertThat(result).containsExactly(new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33"));
        assertThat(sum(result)).isEqualByComparingTo("100.00");
    }

    @Test
    void theLeftoverGoesToTheBiggestRemainderNotToTheBiggestAmount() {
        // 2, 1 and 4 out of 7 are 28.5714..%, 14.2857..% and 57.1428..%. Rounded down they add up to 99.99.
        // The one hundredth that is missing goes to the share that lost the most by rounding down: the middle one.
        List<BigDecimal> result = Percentages.of(amounts("2.00", "1.00", "4.00"));

        assertThat(result).containsExactly(new BigDecimal("28.57"), new BigDecimal("14.29"), new BigDecimal("57.14"));
        assertThat(sum(result)).isEqualByComparingTo("100.00");
    }

    @Test
    void aTinyShareKeepsItsTwoDecimalsAndNeverGoesBelowZero() {
        List<BigDecimal> result = Percentages.of(amounts("999999.99", "0.01"));

        assertThat(result).containsExactly(new BigDecimal("100.00"), new BigDecimal("0.00"));
    }

    @Test
    void theSumIsAlwaysExactlyOneHundredAndEveryShareIsWithinOneHundredthOfTheTrueValue() {
        Random random = new Random(20261222);
        for (int round = 0; round < 2000; round++) {
            int size = 1 + random.nextInt(12);
            List<BigDecimal> values = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                values.add(BigDecimal.valueOf(1 + random.nextInt(50_000_000), 2));
            }

            List<BigDecimal> result = Percentages.of(values);

            assertThat(result).hasSize(size);
            assertThat(sum(result)).as("round %d: %s", round, values).isEqualByComparingTo("100.00");
            BigDecimal total = sum(values);
            for (int i = 0; i < size; i++) {
                BigDecimal exact = values.get(i).multiply(BigDecimal.valueOf(100)).divide(total, 10, java.math.RoundingMode.HALF_UP);
                assertThat(result.get(i).subtract(exact).abs()).isLessThan(new BigDecimal("0.0101"));
                assertThat(result.get(i).scale()).isEqualTo(2);
            }
        }
    }
}
