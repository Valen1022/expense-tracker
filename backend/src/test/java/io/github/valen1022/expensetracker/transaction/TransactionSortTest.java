package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.valen1022.expensetracker.common.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;

class TransactionSortTest {

    @Test
    void noSortMeansNewestDateFirstWithTheNewestIdWinningTies() {
        Sort expected = Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id"));

        assertThat(TransactionSort.parse(null)).isEqualTo(expected);
        assertThat(TransactionSort.parse("")).isEqualTo(expected);
        assertThat(TransactionSort.parse("   ")).isEqualTo(expected);
    }

    @Test
    void aColumnAloneSortsAscendingAndTheIdFollowsTheSameDirection() {
        assertThat(TransactionSort.parse("amount")).isEqualTo(Sort.by(Sort.Order.asc("amount"), Sort.Order.asc("id")));
        assertThat(TransactionSort.parse("amount,desc"))
                .isEqualTo(Sort.by(Sort.Order.desc("amount"), Sort.Order.desc("id")));
        assertThat(TransactionSort.parse("createdAt,ASC"))
                .isEqualTo(Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id")));
        assertThat(TransactionSort.parse(" transactionDate , Desc "))
                .isEqualTo(Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"note", "id,asc", "category.name", "amount,sideways", "amount,asc,desc", "amount;drop", ",asc", "AMOUNT"})
    void anythingElseIsABadRequestOnTheSortField(String raw) {
        ApiException thrown = catchThrowableOfType(ApiException.class, () -> TransactionSort.parse(raw));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getFieldErrors()).hasSize(1);
        assertThat(thrown.getFieldErrors().get(0).field()).isEqualTo("sort");
    }
}
