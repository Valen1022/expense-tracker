package io.github.valen1022.expensetracker.summary;

import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.transaction.Transaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Sums done by the database, so a month with thousands of rows still costs two queries. A month is the half-open
 * range from the first day up to, not including, the first day of the next month.
 */
public interface SummaryRepository extends Repository<Transaction, Long> {

    record CategoryTotal(long categoryId, String name, CategoryType type, BigDecimal total) {
    }

    record DayTotal(LocalDate date, BigDecimal total) {
    }

    @Query("""
            select new io.github.valen1022.expensetracker.summary.SummaryRepository$CategoryTotal(
                       c.id, c.name, c.type, sum(t.amount))
            from Transaction t join t.category c
            where t.userId = :userId and t.transactionDate >= :from and t.transactionDate < :until
            group by c.id, c.name, c.type
            """)
    List<CategoryTotal> totalsByCategory(
            @Param("userId") long userId, @Param("from") LocalDate from, @Param("until") LocalDate until);

    @Query("""
            select new io.github.valen1022.expensetracker.summary.SummaryRepository$DayTotal(
                       t.transactionDate, sum(t.amount))
            from Transaction t join t.category c
            where t.userId = :userId and c.type = io.github.valen1022.expensetracker.category.CategoryType.EXPENSE
              and t.transactionDate >= :from and t.transactionDate < :until
            group by t.transactionDate
            """)
    List<DayTotal> expenseByDay(
            @Param("userId") long userId, @Param("from") LocalDate from, @Param("until") LocalDate until);
}
