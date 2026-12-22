package io.github.valen1022.expensetracker.summary;

import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SummaryService {

    private static final Pattern SHAPE = Pattern.compile("\\d{4}-(0[1-9]|1[0-2])");
    static final YearMonth FIRST_MONTH = YearMonth.of(2000, 1);
    static final YearMonth LAST_MONTH = YearMonth.of(2099, 12);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final SummaryRepository summaries;

    public SummaryService(SummaryRepository summaries) {
        this.summaries = summaries;
    }

    @Transactional(readOnly = true)
    public MonthlySummary monthly(long userId, String monthText) {
        YearMonth month = parse(monthText);
        LocalDate from = month.atDay(1);
        LocalDate until = month.plusMonths(1).atDay(1);

        List<SummaryRepository.CategoryTotal> totals = summaries.totalsByCategory(userId, from, until);
        BigDecimal income = sum(totals, CategoryType.INCOME);
        BigDecimal expense = sum(totals, CategoryType.EXPENSE);

        List<SummaryRepository.CategoryTotal> spent = totals.stream()
                .filter(t -> t.type() == CategoryType.EXPENSE)
                .sorted(Comparator.comparing(SummaryRepository.CategoryTotal::total)
                        .reversed()
                        .thenComparing(SummaryRepository.CategoryTotal::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(SummaryRepository.CategoryTotal::categoryId))
                .toList();
        List<BigDecimal> percents = Percentages.of(spent.stream().map(SummaryRepository.CategoryTotal::total).toList());
        List<MonthlySummary.CategoryShare> byCategory = new ArrayList<>();
        for (int i = 0; i < spent.size(); i++) {
            SummaryRepository.CategoryTotal t = spent.get(i);
            byCategory.add(new MonthlySummary.CategoryShare(t.categoryId(), t.name(), t.total(), percents.get(i)));
        }

        Map<LocalDate, BigDecimal> perDay = new HashMap<>();
        summaries.expenseByDay(userId, from, until).forEach(d -> perDay.put(d.date(), d.total()));
        List<MonthlySummary.DayExpense> daily = new ArrayList<>();
        for (LocalDate day = from; day.isBefore(until); day = day.plusDays(1)) {
            daily.add(new MonthlySummary.DayExpense(day, perDay.getOrDefault(day, ZERO)));
        }

        BigDecimal previous = sum(
                summaries.totalsByCategory(userId, month.minusMonths(1).atDay(1), from), CategoryType.EXPENSE);

        return new MonthlySummary(
                income, expense, income.subtract(expense), previous, change(previous, expense), byCategory, daily);
    }

    /** The change from {@code previous} to {@code current} in percent, two decimals; null when there is no base. */
    static BigDecimal change(BigDecimal previous, BigDecimal current) {
        if (previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous).multiply(BigDecimal.valueOf(100)).divide(previous, 2, RoundingMode.HALF_UP);
    }

    public static YearMonth parse(String text) {
        if (text == null || !SHAPE.matcher(text).matches()) {
            throw ApiException.invalidField("month", "must be written yyyy-MM, for example 2026-12");
        }
        YearMonth month = YearMonth.parse(text);
        if (month.isBefore(FIRST_MONTH) || month.isAfter(LAST_MONTH)) {
            throw ApiException.invalidField("month", "must be between 2000-01 and 2099-12");
        }
        return month;
    }

    private static BigDecimal sum(List<SummaryRepository.CategoryTotal> totals, CategoryType type) {
        return totals.stream()
                .filter(t -> t.type() == type)
                .map(SummaryRepository.CategoryTotal::total)
                .reduce(ZERO, BigDecimal::add);
    }
}
