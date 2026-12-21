package io.github.valen1022.expensetracker.category;

import io.github.valen1022.expensetracker.auth.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** There is no DELETE: a category with transactions can only be archived. */
@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @Operation(summary = "List the signed-in user's categories, active ones unless includeArchived=true")
    public List<CategoryResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) CategoryType type,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return categoryService.list(CurrentUser.id(jwt), type, includeArchived);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a category")
    public CategoryResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateCategoryRequest request) {
        return categoryService.create(CurrentUser.id(jwt), request);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Rename or archive a category")
    public CategoryResponse update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody UpdateCategoryRequest request) {
        return categoryService.update(CurrentUser.id(jwt), id, request);
    }
}
