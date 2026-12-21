package io.github.valen1022.expensetracker.transaction;

import io.github.valen1022.expensetracker.category.Category;
import io.github.valen1022.expensetracker.common.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * There is no type column: whether a transaction is income or an expense is the type of its category,
 * so the two can never disagree.
 */
@Entity
@Table(name = "transactions")
public class Transaction extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(length = 255)
    private String note;

    protected Transaction() {
    }

    public Transaction(Long userId, Category category, BigDecimal amount, LocalDate transactionDate, String note) {
        this.userId = userId;
        this.category = category;
        this.amount = amount;
        this.transactionDate = transactionDate;
        this.note = note;
    }

    /** A replacement of everything the caller can edit. The owner and the creation time never change. */
    public void change(Category category, BigDecimal amount, LocalDate transactionDate, String note) {
        this.category = category;
        this.amount = amount;
        this.transactionDate = transactionDate;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Category getCategory() {
        return category;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getTransactionDate() {
        return transactionDate;
    }

    public String getNote() {
        return note;
    }
}
