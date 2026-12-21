package io.github.valen1022.expensetracker.transaction;

import java.math.BigDecimal;
import org.springframework.data.jpa.domain.Specification;

/** Spring Data cannot sum over a specification by itself, so the repository gets this extra method. */
public interface TransactionSums {

    /** The plain sum of the amount of every row the specification matches, not only one page. Zero for none. */
    BigDecimal sumAmount(Specification<Transaction> specification);
}
