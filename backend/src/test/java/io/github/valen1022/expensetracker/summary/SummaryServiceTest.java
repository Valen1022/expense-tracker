package io.github.valen1022.expensetracker.summary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.common.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class SummaryServiceTest {

    private static final long USER = 7L;

    @Mock
    SummaryRepository summaries;

    private SummaryService service() {
        return new SummaryService(summaries);
    }

    private static SummaryRepository.CategoryTotal total(long id, String name, CategoryType type, String amount) {
        return new SummaryRepository.CategoryTotal(id, name, type, new BigDecimal(amount));
    }

    @Test
    void theBalanceIsIncomeMinusExpense() {
        // TC-21: income 8,500,000 and expense 3,120,000 give a balance of 5,380,000.
        when(summaries.totalsByCategory(anyLong(), any(), any()))
                .thenReturn(List.of(
                        total(1, "Salary", CategoryType.INCOME, "8500000.00"),
                        total(2, "Rent", CategoryType.EXPENSE, "2000000.00"),
                        total(3, "Food", CategoryType.EXPENSE, "1120000.00")));

        MonthlySummary summary = service().monthly(USER, "2026-11");

        assertThat(summary.totalIncome()).isEqualByComparingTo("8500000");
        assertThat(summary.totalExpense()).isEqualByComparingTo("3120000");
        assertThat(summary.balance()).isEqualByComparingTo("5380000");
        assertThat(summary.balance().scale()).isEqualTo(2);
    }

    @Test
    void anOverspentMonthHasANegativeBalance() {
        when(summaries.totalsByCategory(anyLong(), any(), any()))
                .thenReturn(List.of(total(1, "Salary", CategoryType.INCOME, "100.00"), total(2, "Rent", CategoryType.EXPENSE, "250.50")));

        assertThat(service().monthly(USER, "2026-11").balance()).isEqualByComparingTo("-150.50");
    }

    @Test
    void aMonthWithNothingIsAllZerosWithEveryDayListed() {
        when(summaries.totalsByCategory(anyLong(), any(), any())).thenReturn(List.of());

        MonthlySummary summary = service().monthly(USER, "2026-12");

        assertThat(summary.totalIncome()).isEqualTo(new BigDecimal("0.00"));
        assertThat(summary.totalExpense()).isEqualTo(new BigDecimal("0.00"));
        assertThat(summary.balance()).isEqualTo(new BigDecimal("0.00"));
        assertThat(summary.byCategory()).isEmpty();
        assertThat(summary.daily()).hasSize(31).allSatisfy(d -> assertThat(d.expense()).isEqualTo(new BigDecimal("0.00")));
    }

    @Test
    void theMonthIsAskedForAsTheFirstDayUpToButNotIncludingTheFirstOfTheNext() {
        when(summaries.totalsByCategory(anyLong(), any(), any())).thenReturn(List.of());

        service().monthly(USER, "2026-12");
        service().monthly(USER, "2028-02");

        verify(summaries).totalsByCategory(USER, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));
        verify(summaries).expenseByDay(USER, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));
        verify(summaries).totalsByCategory(USER, LocalDate.of(2028, 2, 1), LocalDate.of(2028, 3, 1));
    }

    @Test
    void theLastMonthWeSupportReachesIntoYear2100WithoutTrouble() {
        when(summaries.totalsByCategory(anyLong(), any(), any())).thenReturn(List.of());

        assertThat(service().monthly(USER, "2099-12").daily()).hasSize(31);

        verify(summaries).totalsByCategory(eq(USER), eq(LocalDate.of(2099, 12, 1)), eq(LocalDate.of(2100, 1, 1)));
    }

    @Test
    void everyDayOfTheMonthIsThereInOrderAndOnlyDaysWithExpensesHaveAnAmount() {
        when(summaries.totalsByCategory(anyLong(), any(), any())).thenReturn(List.of());
        when(summaries.expenseByDay(anyLong(), any(), any()))
                .thenReturn(List.of(
                        new SummaryRepository.DayTotal(LocalDate.of(2026, 12, 31), new BigDecimal("5.00")),
                        new SummaryRepository.DayTotal(LocalDate.of(2026, 12, 1), new BigDecimal("12.50"))));

        List<MonthlySummary.DayExpense> daily = service().monthly(USER, "2026-12").daily();

        assertThat(daily).hasSize(31);
        assertThat(daily.get(0)).isEqualTo(new MonthlySummary.DayExpense(LocalDate.of(2026, 12, 1), new BigDecimal("12.50")));
        assertThat(daily.get(30)).isEqualTo(new MonthlySummary.DayExpense(LocalDate.of(2026, 12, 31), new BigDecimal("5.00")));
        assertThat(daily.get(14).expense()).isEqualTo(new BigDecimal("0.00"));
        for (int i = 0; i < 31; i++) {
            assertThat(daily.get(i).date()).isEqualTo(LocalDate.of(2026, 12, 1 + i));
        }
    }

    @Test
    void februaryHasTwentyEightOrTwentyNineDays() {
        when(summaries.totalsByCategory(anyLong(), any(), any())).thenReturn(List.of());

        assertThat(service().monthly(USER, "2026-02").daily()).hasSize(28);
        assertThat(service().monthly(USER, "2028-02").daily()).hasSize(29);
        assertThat(service().monthly(USER, "2026-04").daily()).hasSize(30);
    }

    @Test
    void onlyExpensesAreSharedOutAndTheLargestComesFirst() {
        when(summaries.totalsByCategory(anyLong(), any(), any()))
                .thenReturn(List.of(
                        total(1, "Salary", CategoryType.INCOME, "9000.00"),
                        total(2, "Transport", CategoryType.EXPENSE, "250.00"),
                        total(3, "Food", CategoryType.EXPENSE, "750.00")));

        List<MonthlySummary.CategoryShare> shares = service().monthly(USER, "2026-12").byCategory();

        assertThat(shares).extracting(MonthlySummary.CategoryShare::name).containsExactly("Food", "Transport");
        assertThat(shares).extracting(MonthlySummary.CategoryShare::percent)
                .containsExactly(new BigDecimal("75.00"), new BigDecimal("25.00"));
        assertThat(shares.get(0).categoryId()).isEqualTo(3);
    }

    @Test
    void equalAmountsAreOrderedByNameThenByCategoryId() {
        when(summaries.totalsByCategory(anyLong(), any(), any()))
                .thenReturn(List.of(
                        total(5, "bills", CategoryType.EXPENSE, "10.00"),
                        total(9, "Gifts", CategoryType.EXPENSE, "10.00"),
                        total(4, "Bills", CategoryType.EXPENSE, "10.00")));

        List<MonthlySummary.CategoryShare> shares = service().monthly(USER, "2026-12").byCategory();

        assertThat(shares).extracting(MonthlySummary.CategoryShare::categoryId).containsExactly(4L, 5L, 9L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", "2026", "2026-1", "2026-13", "2026-00", "26-12", "2026-12-01", "2026/12", "2026-12 ", " 2026-12", "+2026-12", "abc",
        "\u0662\u0660\u0662\u0666-\u0661\u0662", "1999-12", "2100-01", "0000-01", "9999-12"
    })
    void aMonthThatIsNotWrittenYyyyMmOrIsOutsideTheSupportedYearsIsRefused(String month) {
        ApiException failure = catchThrowableOfType(ApiException.class, () -> service().monthly(USER, month));

        assertThat(failure).isNotNull();
        assertThat(failure.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure.getFieldErrors()).singleElement().satisfies(e -> assertThat(e.field()).isEqualTo("month"));
        verifyNoInteractions(summaries);
    }

    @Test
    void theFirstAndLastSupportedMonthsAreAccepted() {
        when(summaries.totalsByCategory(anyLong(), any(), any())).thenReturn(List.of());

        assertThat(service().monthly(USER, "2000-01").daily()).hasSize(31);
        assertThat(service().monthly(USER, "2099-12").daily()).hasSize(31);
    }

    @Test
    void aMissingMonthIsRefusedToo() {
        ApiException failure = catchThrowableOfType(ApiException.class, () -> service().monthly(USER, null));

        assertThat(failure.getFieldErrors()).singleElement().satisfies(e -> assertThat(e.field()).isEqualTo("month"));
    }

    @Test
    void theChangeAgainstTheMonthBeforeHasTwoDecimalsAndNeedsABase() {
        assertThat(SummaryService.change(new BigDecimal("2800000.00"), new BigDecimal("3120000.00")))
                .isEqualByComparingTo("11.43");
        assertThat(SummaryService.change(new BigDecimal("300.00"), new BigDecimal("100.00")))
                .isEqualByComparingTo("-66.67");
        assertThat(SummaryService.change(new BigDecimal("300.00"), new BigDecimal("0.00")))
                .isEqualByComparingTo("-100");
        assertThat(SummaryService.change(new BigDecimal("0.00"), new BigDecimal("100.00"))).isNull();
    }
}
