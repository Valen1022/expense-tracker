package io.github.valen1022.expensetracker.category;

import jakarta.validation.constraints.Size;

/** Rename, archive, or both. A field that is left out stays as it is. The type never changes. */
public record UpdateCategoryRequest(
        @Size(min = 1, max = 60, message = "must be between 1 and 60 characters")
        String name,

        Boolean archived) {

    public UpdateCategoryRequest {
        name = name == null ? null : name.trim();
    }
}
