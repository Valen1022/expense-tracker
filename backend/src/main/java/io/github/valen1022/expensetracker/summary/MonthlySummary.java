package io.github.valen1022.expensetracker.summary;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * One month of one user's money. Every amount has two decimals. {@code byCategory} lists the expenses only, largest
 * first, and its percentages add up to exactly 100.00 (or the list is empty). {@code daily} has one entry for every
 * day of the month, with 0.00 on the days without an expense. {@code expenseChangePercent} compares the total expense
 * with {@code previousMonthExpense}; it is null when the month before had no expense, and negative when less was spent.
 */
public record MonthlySummary(
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal balance,
        BigDecimal previousMonthExpense,
        BigDecimal expenseChangePercent,
        List<CategoryShare> byCategory,
        List<DayExpense> daily) {

    public record CategoryShare(long categoryId, String name, BigDecimal amount, BigDecimal percent) {
    }

    public record DayExpense(LocalDate date, BigDecimal expense) {
    }
}
