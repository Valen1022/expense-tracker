package io.github.valen1022.expensetracker.transaction;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import org.springframework.data.jpa.domain.Specification;

/** Picked up by Spring Data because its name is the fragment's name plus Impl. */
class TransactionSumsImpl implements TransactionSums {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public BigDecimal sumAmount(Specification<Transaction> specification) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<BigDecimal> query = cb.createQuery(BigDecimal.class);
        Root<Transaction> root = query.from(Transaction.class);
        query.select(cb.sum(root.<BigDecimal>get("amount")));
        query.where(specification.toPredicate(root, query, cb));
        BigDecimal sum = entityManager.createQuery(query).getSingleResult();
        // SUM over no rows is null; the API answers a zero with two decimals like every other amount.
        return sum == null ? BigDecimal.ZERO.setScale(2) : sum;
    }
}
