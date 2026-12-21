package io.github.valen1022.expensetracker.category;

import static io.github.valen1022.expensetracker.category.CategoryType.EXPENSE;
import static io.github.valen1022.expensetracker.category.CategoryType.INCOME;

import java.util.List;

/** The ten categories every new account starts with. */
public final class DefaultCategories {

    public record Seed(String name, CategoryType type) {
    }

    public static final List<Seed> ALL = List.of(
            new Seed("Food and drink", EXPENSE),
            new Seed("Transport", EXPENSE),
            new Seed("Bills and utilities", EXPENSE),
            new Seed("Shopping", EXPENSE),
            new Seed("Health", EXPENSE),
            new Seed("Entertainment", EXPENSE),
            new Seed("Education", EXPENSE),
            new Seed("Other expense", EXPENSE),
            new Seed("Salary", INCOME),
            new Seed("Other income", INCOME));

    private DefaultCategories() {
    }

    public static List<Category> forUser(Long userId) {
        return ALL.stream().map(s -> new Category(userId, s.name(), s.type())).toList();
    }
}
