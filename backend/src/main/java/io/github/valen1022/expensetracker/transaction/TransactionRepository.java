package io.github.valen1022.expensetracker.transaction;

import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** The category comes in the same query, so a page of 20 rows costs one select and not 21. */
    @EntityGraph(attributePaths = "category")
    Page<Transaction> findByUserId(Long userId, Pageable pageable);

    /** Empty for an unknown ID and for another user's ID alike. */
    @EntityGraph(attributePaths = "category")
    Optional<Transaction> findByIdAndUserId(Long id, Long userId);

    @Query("select coalesce(sum(t.amount), 0) from Transaction t where t.userId = :userId")
    BigDecimal sumAmountByUserId(@Param("userId") Long userId);
}
