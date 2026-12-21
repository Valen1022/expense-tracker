package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.valen1022.expensetracker.category.Category;
import io.github.valen1022.expensetracker.category.CategoryRepository;
import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.common.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    private static final long USER = 7L;

    @Mock
    TransactionRepository transactions;

    @Mock
    CategoryRepository categories;

    private TransactionService service() {
        return new TransactionService(transactions, categories);
    }

    private static Category category(long id, String name, CategoryType type, boolean archived) {
        Category category = new Category(USER, name, type);
        ReflectionTestUtils.setField(category, "id", id);
        category.setArchived(archived);
        return category;
    }

    private static Transaction transaction(long id, Category category, String amount, String date) {
        Transaction transaction = new Transaction(USER, category, new BigDecimal(amount), LocalDate.parse(date), null);
        ReflectionTestUtils.setField(transaction, "id", id);
        return transaction;
    }

    private static ApiException error(Runnable call) {
        return catchThrowableOfType(ApiException.class, call::run);
    }

    @Test
    void createStoresTheTransactionForTheCallerWithTwoDecimalsAndTakesTheTypeFromTheCategory() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(food));
        when(transactions.saveAndFlush(any(Transaction.class))).thenAnswer(call -> {
            Transaction saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 412L);
            return saved;
        });

        TransactionResponse response = service().create(
                USER, new TransactionRequest(3L, new BigDecimal("45000"), LocalDate.parse("2026-12-17"), "Lunch with team"));

        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(USER);
        assertThat(saved.getValue().getAmount()).isEqualTo(new BigDecimal("45000.00"));
        assertThat(response.id()).isEqualTo(412L);
        assertThat(response.categoryId()).isEqualTo(3L);
        assertThat(response.categoryName()).isEqualTo("Food and drink");
        assertThat(response.type()).isEqualTo(CategoryType.EXPENSE);
        assertThat(response.amount()).isEqualTo(new BigDecimal("45000.00"));
        assertThat(response.transactionDate()).isEqualTo(LocalDate.parse("2026-12-17"));
        assertThat(response.note()).isEqualTo("Lunch with team");
    }

    @Test
    void anIncomeCategoryMakesAnIncomeTransaction() {
        Category salary = category(9, "Salary", CategoryType.INCOME, false);
        when(categories.findByIdAndUserId(9L, USER)).thenReturn(Optional.of(salary));
        when(transactions.saveAndFlush(any(Transaction.class))).thenAnswer(call -> call.getArgument(0));

        TransactionResponse response = service().create(
                USER, new TransactionRequest(9L, new BigDecimal("8500000.50"), LocalDate.parse("2026-12-01"), null));

        assertThat(response.type()).isEqualTo(CategoryType.INCOME);
        assertThat(response.amount()).isEqualTo(new BigDecimal("8500000.50"));
    }

    @Test
    void aCategoryThatIsNotTheCallersAnswers404AndSavesNothing() {
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.empty());

        ApiException thrown = error(() -> service().create(
                USER, new TransactionRequest(3L, new BigDecimal("10"), LocalDate.parse("2026-12-17"), null)));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(thrown.getMessage()).isEqualTo(TransactionService.CATEGORY_NOT_FOUND);
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void anArchivedCategoryIsRejectedWithAFieldErrorOnCategoryIdAndSavesNothing() {
        when(categories.findByIdAndUserId(3L, USER))
                .thenReturn(Optional.of(category(3, "Food and drink", CategoryType.EXPENSE, true)));

        ApiException thrown = error(() -> service().create(
                USER, new TransactionRequest(3L, new BigDecimal("10"), LocalDate.parse("2026-12-17"), null)));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(thrown.getFieldErrors()).hasSize(1);
        assertThat(thrown.getFieldErrors().get(0).field()).isEqualTo("categoryId");
        verify(transactions, never()).saveAndFlush(any());
    }

    @SuppressWarnings("unchecked")
    private Pageable listedWith(TransactionFilter filter, int page, int size, String sort) {
        when(transactions.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        when(transactions.sumAmount(any())).thenReturn(BigDecimal.ZERO);
        service().list(USER, filter, page, size, sort);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(transactions).findAll(any(Specification.class), pageable.capture());
        return pageable.getValue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void listAsksForNewestFirstWithTheIdAsTieBreakerAndConvertsThePageToZeroBased() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        Page<Transaction> found = new PageImpl<>(
                List.of(transaction(2, food, "45000.00", "2026-12-17"), transaction(1, food, "10.00", "2026-12-17")),
                PageRequest.of(1, 2), 5);
        when(transactions.findAll(any(Specification.class), any(Pageable.class))).thenReturn(found);
        when(transactions.sumAmount(any())).thenReturn(new BigDecimal("1234.50"));

        TransactionPage page = service().list(USER, TransactionFilter.none(), 2, 2, null);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(transactions).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(2);
        assertThat(pageable.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id")));
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.totalAmount()).isEqualTo(new BigDecimal("1234.50"));
        assertThat(page.content()).extracting(TransactionResponse::id).containsExactly(2L, 1L);
    }

    @Test
    void aSizeAboveTheCapIsCutToOneHundred() {
        Pageable pageable = listedWith(TransactionFilter.none(), 1, 500, null);

        assertThat(pageable.getPageSize()).isEqualTo(100);
    }

    @Test
    void aSortFromTheListIsUsedWithTheIdBreakingTiesTheSameWay() {
        Pageable pageable = listedWith(TransactionFilter.none(), 1, 20, "amount,asc");

        assertThat(pageable.getSort()).isEqualTo(Sort.by(Sort.Order.asc("amount"), Sort.Order.asc("id")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPageBelowOneOrASizeBelowOneIsABadRequestOnThatField() {
        ApiException badPage = error(() -> service().list(USER, TransactionFilter.none(), 0, 20, null));
        ApiException badSize = error(() -> service().list(USER, TransactionFilter.none(), 1, 0, null));

        assertThat(badPage.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badPage.getFieldErrors().get(0).field()).isEqualTo("page");
        assertThat(badSize.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badSize.getFieldErrors().get(0).field()).isEqualTo("size");
        verify(transactions, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aFilterThatCanNeverMatchIsABadRequestOnTheFieldAtFaultAndNeverReachesTheDatabase() {
        LocalDate dec1 = LocalDate.parse("2026-12-01");
        LocalDate dec31 = LocalDate.parse("2026-12-31");
        ApiException backwards = error(() -> service().list(
                USER, new TransactionFilter(dec31, dec1, null, null, null), 1, 20, null));
        ApiException fromTooEarly = error(() -> service().list(
                USER, new TransactionFilter(LocalDate.parse("1999-12-31"), null, null, null, null), 1, 20, null));
        ApiException toTooLate = error(() -> service().list(
                USER, new TransactionFilter(null, LocalDate.parse("2100-01-01"), null, null, null), 1, 20, null));
        ApiException longWord = error(() -> service().list(
                USER, new TransactionFilter(null, null, null, null, "x".repeat(256)), 1, 20, null));
        ApiException badSort = error(() -> service().list(USER, TransactionFilter.none(), 1, 20, "note,asc"));

        assertThat(backwards.getFieldErrors().get(0).field()).isEqualTo("from");
        assertThat(fromTooEarly.getFieldErrors().get(0).field()).isEqualTo("from");
        assertThat(toTooLate.getFieldErrors().get(0).field()).isEqualTo("to");
        assertThat(longWord.getFieldErrors().get(0).field()).isEqualTo("q");
        assertThat(badSort.getFieldErrors().get(0).field()).isEqualTo("sort");
        assertThat(List.of(backwards, fromTooEarly, toTooLate, longWord, badSort))
                .allSatisfy(e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(transactions, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void aSearchWordOfExactlyTwoHundredFiftyFiveCharactersIsAccepted() {
        Pageable pageable = listedWith(new TransactionFilter(null, null, null, null, "x".repeat(255)), 1, 20, null);

        assertThat(pageable.getPageSize()).isEqualTo(20);
    }

    // ------------------------------------------------------------------------------ get, update, delete

    private static TransactionRequest request(long categoryId, String amount, String date, String note) {
        return new TransactionRequest(categoryId, new BigDecimal(amount), LocalDate.parse(date), note);
    }

    @Test
    void getReturnsTheCallersTransaction() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.of(transaction(412, food, "45000.00", "2026-12-17")));

        TransactionResponse response = service().get(USER, 412L);

        assertThat(response.id()).isEqualTo(412L);
        assertThat(response.categoryName()).isEqualTo("Food and drink");
    }

    @Test
    void getAnswers404ForATransactionThatIsNotTheCallers() {
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.empty());

        ApiException thrown = error(() -> service().get(USER, 412L));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(thrown.getMessage()).isEqualTo(TransactionService.NOT_FOUND);
    }

    @Test
    void updateReplacesEveryEditableFieldAndTheTypeFollowsTheNewCategory() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        Category salary = category(9, "Salary", CategoryType.INCOME, false);
        Transaction existing = transaction(412, food, "45000.00", "2026-12-17");
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.of(existing));
        when(categories.findByIdAndUserId(9L, USER)).thenReturn(Optional.of(salary));
        when(transactions.saveAndFlush(existing)).thenReturn(existing);

        TransactionResponse response = service().update(USER, 412L, request(9, "250000", "2026-11-15", "Bonus"));

        assertThat(response.id()).isEqualTo(412L);
        assertThat(response.categoryId()).isEqualTo(9L);
        assertThat(response.type()).isEqualTo(CategoryType.INCOME);
        assertThat(response.amount()).isEqualTo(new BigDecimal("250000.00"));
        assertThat(response.transactionDate()).isEqualTo(LocalDate.parse("2026-11-15"));
        assertThat(response.note()).isEqualTo("Bonus");
        assertThat(existing.getUserId()).isEqualTo(USER);
    }

    @Test
    void aTransactionMayStayInItsCategoryAfterThatCategoryIsArchived() {
        Category old = category(3, "Old hobby", CategoryType.EXPENSE, true);
        Transaction existing = transaction(412, old, "45000.00", "2026-12-17");
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.of(existing));
        when(categories.findByIdAndUserId(3L, USER)).thenReturn(Optional.of(old));
        when(transactions.saveAndFlush(existing)).thenReturn(existing);

        TransactionResponse response = service().update(USER, 412L, request(3, "50000", "2026-12-17", "Fixed typo"));

        assertThat(response.categoryId()).isEqualTo(3L);
        assertThat(response.amount()).isEqualTo(new BigDecimal("50000.00"));
    }

    @Test
    void aTransactionCannotMoveIntoAnArchivedCategoryAndStaysAsItWas() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        Category old = category(4, "Old hobby", CategoryType.EXPENSE, true);
        Transaction existing = transaction(412, food, "45000.00", "2026-12-17");
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.of(existing));
        when(categories.findByIdAndUserId(4L, USER)).thenReturn(Optional.of(old));

        ApiException thrown = error(() -> service().update(USER, 412L, request(4, "1", "2026-01-01", "Moved")));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(thrown.getFieldErrors().get(0).field()).isEqualTo("categoryId");
        assertThat(existing.getCategory()).isSameAs(food);
        assertThat(existing.getAmount()).isEqualTo(new BigDecimal("45000.00"));
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void updateAnswers404WithoutLookingAtTheCategoryWhenTheTransactionIsNotTheCallers() {
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.empty());

        ApiException thrown = error(() -> service().update(USER, 412L, request(3, "10", "2026-01-01", null)));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(thrown.getMessage()).isEqualTo(TransactionService.NOT_FOUND);
        verifyNoInteractions(categories);
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void updateAnswers404ForACategoryThatIsNotTheCallersAndChangesNothing() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        Transaction existing = transaction(412, food, "45000.00", "2026-12-17");
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.of(existing));
        when(categories.findByIdAndUserId(77L, USER)).thenReturn(Optional.empty());

        ApiException thrown = error(() -> service().update(USER, 412L, request(77, "1", "2026-01-01", null)));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(thrown.getMessage()).isEqualTo(TransactionService.CATEGORY_NOT_FOUND);
        assertThat(existing.getAmount()).isEqualTo(new BigDecimal("45000.00"));
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void deleteRemovesTheCallersTransaction() {
        Category food = category(3, "Food and drink", CategoryType.EXPENSE, false);
        Transaction existing = transaction(412, food, "45000.00", "2026-12-17");
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.of(existing));

        service().delete(USER, 412L);

        verify(transactions).delete(existing);
    }

    @Test
    void deleteAnswers404ForATransactionThatIsNotTheCallersAndDeletesNothing() {
        when(transactions.findByIdAndUserId(412L, USER)).thenReturn(Optional.empty());

        ApiException thrown = error(() -> service().delete(USER, 412L));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(transactions, never()).delete(any(Transaction.class));
    }
}
