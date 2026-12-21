package io.github.valen1022.expensetracker.summary;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Turns amounts into percentages of their total with two decimals that add up to exactly 100.00. Rounding each share
 * on its own can leave the sum at 99.99 or 100.01, so every share is rounded down and the hundredths that are left go
 * one each to the shares with the biggest remainders (the largest remainder method).
 */
final class Percentages {

    private static final BigInteger WHOLE = BigInteger.valueOf(10_000); // 100.00 percent in hundredths

    private Percentages() {
    }

    /** Same order as the input. An empty list, or amounts that add up to zero, gives zeros. */
    static List<BigDecimal> of(List<BigDecimal> amounts) {
        BigInteger total = BigInteger.ZERO;
        List<BigInteger> cents = new ArrayList<>();
        for (BigDecimal amount : amounts) {
            BigInteger value = amount.movePointRight(2).toBigIntegerExact();
            cents.add(value);
            total = total.add(value);
        }
        List<BigDecimal> result = new ArrayList<>();
        if (total.signum() == 0) {
            amounts.forEach(a -> result.add(BigDecimal.ZERO.setScale(2)));
            return result;
        }

        int count = cents.size();
        long[] floors = new long[count];
        BigInteger[] remainders = new BigInteger[count];
        long assigned = 0;
        for (int i = 0; i < count; i++) {
            BigInteger[] divided = cents.get(i).multiply(WHOLE).divideAndRemainder(total);
            floors[i] = divided[0].longValueExact();
            remainders[i] = divided[1];
            assigned += floors[i];
        }

        long left = WHOLE.longValueExact() - assigned;
        List<Integer> byRemainder = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            byRemainder.add(i);
        }
        // The sort is stable, so equal remainders go to the one that comes first in the input.
        byRemainder.sort(Comparator.comparing((Integer i) -> remainders[i]).reversed());
        for (int k = 0; k < left; k++) {
            floors[byRemainder.get(k)]++;
        }

        for (long hundredths : floors) {
            result.add(BigDecimal.valueOf(hundredths, 2));
        }
        return result;
    }
}
