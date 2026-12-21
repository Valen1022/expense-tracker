package io.github.valen1022.expensetracker.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 60, message = "must be at most 60 characters")
        String name,

        @NotNull(message = "must not be null")
        CategoryType type) {

    /** Trim here so validation, the duplicate check and storage all see the same name. */
    public CreateCategoryRequest {
        name = name == null ? null : name.trim();
    }
}
