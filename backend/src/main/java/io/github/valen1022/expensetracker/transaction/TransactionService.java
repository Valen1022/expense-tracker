package io.github.valen1022.expensetracker.transaction;

import io.github.valen1022.expensetracker.category.Category;
import io.github.valen1022.expensetracker.category.CategoryRepository;
import io.github.valen1022.expensetracker.common.ApiException;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

    /** Newest date first; the ID breaks ties so rows added on the same day keep a stable order. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id"));

    private final TransactionRepository transactions;
    private final CategoryRepository categories;

    public TransactionService(TransactionRepository transactions, CategoryRepository categories) {
        this.transactions = transactions;
        this.categories = categories;
    }

    /** {@code page} starts at 1. A size above {@value #MAX_SIZE} is cut down to it. */
    @Transactional(readOnly = true)
    public TransactionPage list(long userId, int page, int size) {
        if (page < 1) {
            throw ApiException.invalidField("page", "must be at least 1");
        }
        if (size < 1) {
            throw ApiException.invalidField("size", "must be at least 1");
        }
        int pageSize = Math.min(size, MAX_SIZE);

        Page<Transaction> found = transactions.findByUserId(userId, PageRequest.of(page - 1, pageSize, NEWEST_FIRST));
        List<TransactionResponse> content = found.getContent().stream().map(TransactionResponse::from).toList();
        BigDecimal total = transactions.sumAmountByUserId(userId);
        return new TransactionPage(content, page, pageSize, found.getTotalElements(), found.getTotalPages(), total);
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
