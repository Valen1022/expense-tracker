package io.github.valen1022.expensetracker.category;

public record CategoryResponse(Long id, String name, CategoryType type, boolean archived) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getType(), category.isArchived());
    }
}
