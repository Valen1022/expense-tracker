package io.github.valen1022.expensetracker.category;

import io.github.valen1022.expensetracker.common.ApiException;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every method takes the caller's user ID from the token and filters by it. A category that belongs
 * to someone else answers 404, the same as one that does not exist, so IDs reveal nothing.
 */
@Service
public class CategoryService {

    static final String DUPLICATE = "This category already exists";
    static final String NOT_FOUND = "Category not found";

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    /** In creation order, so the ten defaults keep the order they were seeded in. Archived ones only on request. */
    @Transactional(readOnly = true)
    public List<CategoryResponse> list(long userId, CategoryType type, boolean includeArchived) {
        List<Category> found;
        if (type == null) {
            found = includeArchived
                    ? categories.findByUserIdOrderByIdAsc(userId)
                    : categories.findByUserIdAndArchivedFalseOrderByIdAsc(userId);
        } else {
            found = includeArchived
                    ? categories.findByUserIdAndTypeOrderByIdAsc(userId, type)
                    : categories.findByUserIdAndTypeAndArchivedFalseOrderByIdAsc(userId, type);
        }
        return found.stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    public CategoryResponse create(long userId, CreateCategoryRequest request) {
        // The column collation ignores case, so "food and drink" finds "Food and drink".
        if (categories.existsByUserIdAndTypeAndName(userId, request.type(), request.name())) {
            throw ApiException.conflict(DUPLICATE);
        }
        try {
            return CategoryResponse.from(
                    categories.saveAndFlush(new Category(userId, request.name(), request.type())));
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same name arrived together; the unique index let only one in.
            throw ApiException.conflict(DUPLICATE);
        }
    }

    @Transactional
    public CategoryResponse update(long userId, long id, UpdateCategoryRequest request) {
        if (request.name() == null && request.archived() == null) {
            throw ApiException.badRequest("Send at least one of name or archived");
        }
        Category category = categories.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));

        if (request.name() != null && !request.name().equals(category.getName())) {
            // Another category of the same type with this name blocks the rename. The category itself
            // does not, so changing only the letter case ("food" to "Food") is allowed.
            if (categories.existsByUserIdAndTypeAndNameAndIdNot(userId, category.getType(), request.name(), id)) {
                throw ApiException.conflict(DUPLICATE);
            }
            category.rename(request.name());
        }
        if (request.archived() != null) {
            category.setArchived(request.archived());
        }
        try {
            return CategoryResponse.from(categories.saveAndFlush(category));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict(DUPLICATE);
        }
    }
}
