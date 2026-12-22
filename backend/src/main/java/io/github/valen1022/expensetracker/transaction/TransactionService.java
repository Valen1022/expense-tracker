package io.github.valen1022.expensetracker.transaction;

import io.github.valen1022.expensetracker.category.Category;
import io.github.valen1022.expensetracker.category.CategoryRepository;
import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.summary.SummaryService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every method takes the caller's user ID from the token and filters by it. A transaction or a
 * category that belongs to someone else answers 404, the same as one that does not exist, so IDs
 * reveal nothing.
 */
@Service
public class TransactionService {

    static final String NOT_FOUND = "Transaction not found";
    static final String CATEGORY_NOT_FOUND = "Category not found";
    static final String CATEGORY_ARCHIVED = "is archived; choose an active category";

    static final int DEFAULT_SIZE = 20;
    static final int MAX_SIZE = 100;
    /** The note column is 255 characters, so a longer search word could never match anything. */
    static final int MAX_NOTE_LENGTH = 255;

    static final String Q_TOO_LONG = "must be at most 255 characters";
    static final String FROM_AFTER_TO = "must not be after the to date";

    private final TransactionRepository transactions;
    private final CategoryRepository categories;

    public TransactionService(TransactionRepository transactions, CategoryRepository categories) {
        this.transactions = transactions;
        this.categories = categories;
    }

    /**
     * One page of the caller's transactions that match the filter. {@code page} starts at 1 and a size above
     * {@value #MAX_SIZE} is cut down to it. {@code sort} is null for the default, newest date first. The total
     * covers every matching row, not only this page.
     */
    @Transactional(readOnly = true)
    public TransactionPage list(long userId, TransactionFilter filter, int page, int size, String sort) {
        if (page < 1) {
            throw ApiException.invalidField("page", "must be at least 1");
        }
        if (size < 1) {
            throw ApiException.invalidField("size", "must be at least 1");
        }
        TransactionFilter checked = check(filter);
        Sort order = TransactionSort.parse(sort);
        int pageSize = Math.min(size, MAX_SIZE);

        Specification<Transaction> matching = TransactionSpecifications.matching(userId, checked);
        Page<Transaction> found = transactions.findAll(matching, PageRequest.of(page - 1, pageSize, order));
        List<TransactionResponse> content = found.getContent().stream().map(TransactionResponse::from).toList();
        BigDecimal total = transactions.sumAmount(matching);
        return new TransactionPage(content, page, pageSize, found.getTotalElements(), found.getTotalPages(), total);
    }

    /** Every transaction of one month (yyyy-MM) as CSV, newest first. */
    @Transactional(readOnly = true)
    public String export(long userId, String monthText) {
        YearMonth month = SummaryService.parse(monthText);
        TransactionFilter filter = new TransactionFilter(month.atDay(1), month.atEndOfMonth(), null, null, null);
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "transactionDate", "id");
        return TransactionCsv.of(transactions
                .findAll(TransactionSpecifications.matching(userId, filter), newestFirst)
                .stream()
                .map(TransactionResponse::from)
                .toList());
    }

    /** Rejects what no row could match or the database could not take, and tidies the search word. */
    private static TransactionFilter check(TransactionFilter filter) {
        requireSupported("from", filter.from());
        requireSupported("to", filter.to());
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw ApiException.invalidField("from", FROM_AFTER_TO);
        }
        String q = filter.q() == null ? null : filter.q().strip();
        if (q != null && q.isEmpty()) {
            q = null;
        }
        if (q != null && q.length() > MAX_NOTE_LENGTH) {
            throw ApiException.invalidField("q", Q_TOO_LONG);
        }
        return new TransactionFilter(filter.from(), filter.to(), filter.categoryId(), filter.type(), q);
    }

    /** The same range a transaction date may have; a year such as 10000 would be a server error in the database. */
    private static void requireSupported(String field, LocalDate date) {
        if (date != null && (date.isBefore(SupportedDateValidator.FIRST) || date.isAfter(SupportedDateValidator.LAST))) {
            throw ApiException.invalidField(field, "must be between 2000-01-01 and 2099-12-31");
        }
    }

    @Transactional
    public TransactionResponse create(long userId, TransactionRequest request) {
        Category category = findCategory(userId, request.categoryId());
        if (category.isArchived()) {
            // A new transaction needs an active category.
            throw ApiException.invalidField("categoryId", CATEGORY_ARCHIVED);
        }
        Transaction transaction = new Transaction(
                userId, category, request.amount().setScale(2), request.transactionDate(), request.note());
        return TransactionResponse.from(transactions.saveAndFlush(transaction));
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(long userId, long id) {
        return TransactionResponse.from(find(userId, id));
    }

    /**
     * Replaces the transaction. The same rules as a new one, with one exception: a transaction may stay in
     * its category after that category is archived, so that fixing a typo in an old note is not blocked.
     */
    @Transactional
    public TransactionResponse update(long userId, long id, TransactionRequest request) {
        Transaction transaction = find(userId, id);
        Category category = findCategory(userId, request.categoryId());
        boolean staysInItsCategory = category.getId().equals(transaction.getCategory().getId());
        if (category.isArchived() && !staysInItsCategory) {
            throw ApiException.invalidField("categoryId", CATEGORY_ARCHIVED);
        }
        transaction.change(category, request.amount().setScale(2), request.transactionDate(), request.note());
        return TransactionResponse.from(transactions.saveAndFlush(transaction));
    }

    @Transactional
    public void delete(long userId, long id) {
        transactions.delete(find(userId, id));
    }

    /** Someone else's transaction looks exactly like one that does not exist. */
    private Transaction find(long userId, long id) {
        return transactions.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    /** Someone else's category looks exactly like a category that does not exist. */
    private Category findCategory(long userId, long categoryId) {
        return categories.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> ApiException.notFound(CATEGORY_NOT_FOUND));
    }
}
