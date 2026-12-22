package io.github.valen1022.expensetracker.budget;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** The limit for one expense category in one month. {@code period} is the first day of that month. */
@Entity
@Table(name = "budgets")
public class Budget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Column(nullable = false)
    private LocalDate period;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    protected Budget() {
    }

    public Budget(Long userId, Long categoryId, LocalDate period, BigDecimal amount) {
        this.userId = userId;
        this.categoryId = categoryId;
        this.period = period;
        this.amount = amount;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
