package io.github.valen1022.expensetracker.budget;

import io.github.valen1022.expensetracker.category.Category;
import io.github.valen1022.expensetracker.category.CategoryRepository;
import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.summary.SummaryRepository;
import io.github.valen1022.expensetracker.summary.SummaryService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Budgets of expense categories, one per category and month. As everywhere, another user's category answers 404.
 * An archived category gets no new budget, but one it already has can still be changed or removed.
 */
@Service
public class BudgetService {

    static final String CATEGORY_NOT_FOUND = "Category not found";
    static final String BUDGET_NOT_FOUND = "Budget not found";
    static final String NOT_AN_EXPENSE = "must be an expense category";
    static final String ARCHIVED = "is archived; choose an active category";

    private final BudgetRepository budgets;
    private final CategoryRepository categories;
    private final SummaryRepository summaries;

    public BudgetService(BudgetRepository budgets, CategoryRepository categories, SummaryRepository summaries) {
        this.budgets = budgets;
        this.categories = categories;
        this.summaries = summaries;
    }

    /** The budgets of one month, by category name. */
    @Transactional(readOnly = true)
    public List<BudgetResponse> list(long userId, String monthText) {
        YearMonth month = SummaryService.parse(monthText);
        List<Budget> found = budgets.findByUserIdAndPeriod(userId, month.atDay(1));
        if (found.isEmpty()) {
            return List.of();
        }
        Map<Long, Category> owned = categories.findByUserIdOrderByIdAsc(userId).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
        Map<Long, BigDecimal> spent = spentPerCategory(userId, month);
        return found.stream()
                .map(b -> BudgetResponse.of(
                        b.getCategoryId(),
                        owned.get(b.getCategoryId()).getName(),
                        month.toString(),
                        b.getAmount(),
                        spent.getOrDefault(b.getCategoryId(), BigDecimal.ZERO)))
                .sorted(Comparator.comparing(BudgetResponse::categoryName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(BudgetResponse::categoryId))
                .toList();
    }

    /** Creates the budget or replaces its amount. */
    @Transactional
    public BudgetResponse save(long userId, String monthText, long categoryId, BigDecimal amount) {
        YearMonth month = SummaryService.parse(monthText);
        Category category = categories.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> ApiException.notFound(CATEGORY_NOT_FOUND));
        if (category.getType() != CategoryType.EXPENSE) {
            throw ApiException.invalidField("categoryId", NOT_AN_EXPENSE);
        }
        LocalDate period = month.atDay(1);
        String name = category.getName();
        if (category.isArchived()
                && budgets.findByUserIdAndCategoryIdAndPeriod(userId, categoryId, period).isEmpty()) {
            throw ApiException.invalidField("categoryId", ARCHIVED);
        }
        budgets.save(userId, categoryId, period, amount.setScale(2));
        BigDecimal spent = spentPerCategory(userId, month).getOrDefault(categoryId, BigDecimal.ZERO);
        return BudgetResponse.of(categoryId, name, month.toString(), amount, spent);
    }

    @Transactional
    public void delete(long userId, String monthText, long categoryId) {
        YearMonth month = SummaryService.parse(monthText);
        Budget budget = budgets.findByUserIdAndCategoryIdAndPeriod(userId, categoryId, month.atDay(1))
                .orElseThrow(() -> ApiException.notFound(BUDGET_NOT_FOUND));
        budgets.delete(budget);
    }

    /** The warning for a category in the month of {@code date}, or null when it has no budget or is under 80%. */
    @Transactional(readOnly = true)
    public BudgetNotice noticeFor(long userId, long categoryId, LocalDate date) {
        YearMonth month = YearMonth.from(date);
        Budget budget = budgets.findByUserIdAndCategoryIdAndPeriod(userId, categoryId, month.atDay(1)).orElse(null);
        if (budget == null) {
            return null;
        }
        String name = categories.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> ApiException.notFound(CATEGORY_NOT_FOUND))
                .getName();
        BigDecimal spent = spentPerCategory(userId, month).getOrDefault(categoryId, BigDecimal.ZERO);
        BudgetResponse usage = BudgetResponse.of(categoryId, name, month.toString(), budget.getAmount(), spent);
        if (usage.status() == BudgetStatus.OK) {
            return null;
        }
        return new BudgetNotice(categoryId, name, month.toString(), usage.percentUsed(), usage.status());
    }

    private Map<Long, BigDecimal> spentPerCategory(long userId, YearMonth month) {
        return summaries.totalsByCategory(userId, month.atDay(1), month.plusMonths(1).atDay(1)).stream()
                .collect(Collectors.toMap(
                        SummaryRepository.CategoryTotal::categoryId, SummaryRepository.CategoryTotal::total));
    }
}
