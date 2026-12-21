package io.github.valen1022.expensetracker.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.github.valen1022.expensetracker.common.ApiException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    private static final long USER = 7L;

    @Mock
    CategoryRepository categories;

    private CategoryService service() {
        return new CategoryService(categories);
    }

    private static Category category(long id, String name, CategoryType type, boolean archived) {
        Category category = new Category(USER, name, type);
        ReflectionTestUtils.setField(category, "id", id);
        category.setArchived(archived);
        return category;
    }

    private static ApiException error(Runnable call) {
        return catchThrowableOfType(ApiException.class, call::run);
    }

    @Test
    void listPicksTheRightQueryForEachCombinationOfFilters() {
        Category food = category(1, "Food and drink", CategoryType.EXPENSE, false);
        when(categories.findByUserIdAndArchivedFalseOrderByIdAsc(USER)).thenReturn(List.of(food));
        when(categories.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(food));
        when(categories.findByUserIdAndTypeAndArchivedFalseOrderByIdAsc(USER, CategoryType.EXPENSE)).thenReturn(List.of(food));
        when(categories.findByUserIdAndTypeOrderByIdAsc(USER, CategoryType.INCOME)).thenReturn(List.of());

        CategoryService service = service();

        assertThat(service.list(USER, null, false)).containsExactly(new CategoryResponse(1L, "Food and drink", CategoryType.EXPENSE, false));
        assertThat(service.list(USER, null, true)).hasSize(1);
        assertThat(service.list(USER, CategoryType.EXPENSE, false)).hasSize(1);
        assertThat(service.list(USER, CategoryType.INCOME, true)).isEmpty();
    }

    @Test
    void createSavesATrimmedNameForTheCaller() {
        when(categories.existsByUserIdAndTypeAndName(USER, CategoryType.EXPENSE, "Pets")).thenReturn(false);
        when(categories.saveAndFlush(any(Category.class))).thenAnswer(inv -> {
            Category saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });

        CategoryResponse response = service().create(USER, new CreateCategoryRequest("  Pets ", CategoryType.EXPENSE));

        assertThat(response).isEqualTo(new CategoryResponse(42L, "Pets", CategoryType.EXPENSE, false));
        org.mockito.ArgumentCaptor<Category> captor = org.mockito.ArgumentCaptor.forClass(Category.class);
        verify(categories).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER);
        assertThat(captor.getValue().isArchived()).isFalse();
    }

    @Test
    void createRefusesAnExistingNameOfTheSameType() {
        when(categories.existsByUserIdAndTypeAndName(USER, CategoryType.EXPENSE, "food and drink")).thenReturn(true);

        ApiException e = error(() -> service().create(USER, new CreateCategoryRequest("food and drink", CategoryType.EXPENSE)));

        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.getMessage()).isEqualTo("This category already exists");
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void createTurnsAUniqueIndexRaceIntoTheSameConflict() {
        when(categories.existsByUserIdAndTypeAndName(USER, CategoryType.EXPENSE, "Pets")).thenReturn(false);
        when(categories.saveAndFlush(any(Category.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        ApiException e = error(() -> service().create(USER, new CreateCategoryRequest("Pets", CategoryType.EXPENSE)));

        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.getMessage()).isEqualTo("This category already exists");
    }

    @Test
    void renameChangesOnlyTheName() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(food));
        when(categories.existsByUserIdAndTypeAndNameAndIdNot(USER, CategoryType.EXPENSE, "Groceries", 3L)).thenReturn(false);
        when(categories.saveAndFlush(food)).thenReturn(food);

        CategoryResponse response = service().update(USER, 3L, new UpdateCategoryRequest(" Groceries ", null));

        assertThat(response).isEqualTo(new CategoryResponse(3L, "Groceries", CategoryType.EXPENSE, false));
    }

    @Test
    void renameToAnotherCategorysNameIsAConflict() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(food));
        when(categories.existsByUserIdAndTypeAndNameAndIdNot(USER, CategoryType.EXPENSE, "Transport", 3L)).thenReturn(true);

        ApiException e = error(() -> service().update(USER, 3L, new UpdateCategoryRequest("Transport", null)));

        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(food.getName()).isEqualTo("Food and drink");
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void changingOnlyTheLetterCaseOfItsOwnNameIsAllowed() {
        Category food = category(3, "food and drink", CategoryType.EXPENSE, false);
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(food));
        // The collation matches "Food and drink" with the category's own row, which the query leaves out.
        when(categories.existsByUserIdAndTypeAndNameAndIdNot(USER, CategoryType.EXPENSE, "Food and drink", 3L)).thenReturn(false);
        when(categories.saveAndFlush(food)).thenReturn(food);

        assertThat(service().update(USER, 3L, new UpdateCategoryRequest("Food and drink", null)).name())
                .isEqualTo("Food and drink");
    }

    @Test
    void sendingTheSameNameAgainSkipsTheDuplicateCheck() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(food));
        when(categories.saveAndFlush(food)).thenReturn(food);

        service().update(USER, 3L, new UpdateCategoryRequest("Food and drink", null));

        verify(categories, never()).existsByUserIdAndTypeAndNameAndIdNot(any(), any(), any(), any());
    }

    @Test
    void archiveAndRestoreFlipTheFlag() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(food));
        when(categories.saveAndFlush(food)).thenReturn(food);

        assertThat(service().update(USER, 3L, new UpdateCategoryRequest(null, true)).archived()).isTrue();
        assertThat(service().update(USER, 3L, new UpdateCategoryRequest(null, false)).archived()).isFalse();
    }

    @Test
    void anUnknownOrForeignCategoryIsNotFound() {
        when(categories.findByIdAndUserId(99L, USER)).thenReturn(Optional.empty());

        ApiException e = error(() -> service().update(USER, 99L, new UpdateCategoryRequest("Pets", null)));

        assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(categories).findByIdAndUserId(99L, USER);
        verifyNoMoreInteractions(categories);
    }

    @Test
    void anEmptyUpdateIsABadRequest() {
        ApiException e = error(() -> service().update(USER, 3L, new UpdateCategoryRequest(null, null)));

        assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(categories, never()).findByIdAndUserId(any(), any());
    }
}
