package io.github.valen1022.expensetracker.budget;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

    List<Budget> findByUserIdAndPeriod(Long userId, LocalDate period);

    Optional<Budget> findByUserIdAndCategoryIdAndPeriod(Long userId, Long categoryId, LocalDate period);

    /** One statement, so two saves at the same moment cannot collide on the unique key. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            value = """
                    INSERT INTO budgets (user_id, category_id, period, amount)
                    VALUES (:userId, :categoryId, :period, :amount)
                    ON DUPLICATE KEY UPDATE amount = :amount
                    """,
            nativeQuery = true)
    void save(
            @Param("userId") long userId,
            @Param("categoryId") long categoryId,
            @Param("period") LocalDate period,
            @Param("amount") BigDecimal amount);
}
