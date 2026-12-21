package io.github.valen1022.expensetracker.transaction;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Builds the WHERE clause of a list request. The owner is always part of it. */
final class TransactionSpecifications {

    /** A character that is not special in LIKE or in a MySQL string, so no doubled backslashes are needed. */
    static final char LIKE_ESCAPE = '!';

    private TransactionSpecifications() {
    }

    static Specification<Transaction> matching(long userId, TransactionFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.equal(root.get("userId"), userId));
            if (filter.from() != null) {
                all.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("transactionDate"), filter.from()));
            }
            if (filter.to() != null) {
                all.add(cb.lessThanOrEqualTo(root.<LocalDate>get("transactionDate"), filter.to()));
            }
            if (filter.categoryId() != null) {
                all.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            if (filter.type() != null) {
                // The type of a transaction is the type of its category.
                all.add(cb.equal(root.get("category").get("type"), filter.type()));
            }
            if (filter.q() != null) {
                String pattern = "%" + escapeLike(filter.q().toLowerCase(Locale.ROOT)) + "%";
                all.add(cb.like(cb.lower(root.<String>get("note")), pattern, LIKE_ESCAPE));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    /** Makes %, _ and the escape character itself match as plain characters, as the user typed them. */
    static String escapeLike(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 4);
        for (char c : text.toCharArray()) {
            if (c == '%' || c == '_' || c == LIKE_ESCAPE) {
                escaped.append(LIKE_ESCAPE);
            }
            escaped.append(c);
        }
        return escaped.toString();
    }
}
