package io.github.valen1022.expensetracker.transaction;

import io.github.valen1022.expensetracker.common.ApiException;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Sort;

/**
 * Reads the {@code sort} parameter: a column from a short list, optionally followed by a comma and asc or
 * desc. The ID always breaks ties in the same direction, so rows with the same date or amount keep a stable
 * order from page to page.
 */
final class TransactionSort {

    static final Sort DEFAULT = Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id"));

    static final Set<String> COLUMNS = Set.of("transactionDate", "amount", "createdAt");

    static final String HELP = "must be one of transactionDate, amount or createdAt, optionally followed by ,asc or ,desc";

    private TransactionSort() {
    }

    /** Null or blank means the default: newest transaction date first. */
    static Sort parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT;
        }
        String[] parts = raw.split(",", -1);
        if (parts.length > 2) {
            throw ApiException.invalidField("sort", HELP);
        }
        String column = parts[0].trim();
        if (!COLUMNS.contains(column)) {
            throw ApiException.invalidField("sort", HELP);
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            String word = parts[1].trim().toLowerCase(Locale.ROOT);
            direction = switch (word) {
                case "asc" -> Sort.Direction.ASC;
                case "desc" -> Sort.Direction.DESC;
                default -> throw ApiException.invalidField("sort", HELP);
            };
        }
        return Sort.by(new Sort.Order(direction, column), new Sort.Order(direction, "id"));
    }
}
