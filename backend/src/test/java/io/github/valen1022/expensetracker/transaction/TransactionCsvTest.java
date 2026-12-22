package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** US-13, TC-28. */
class TransactionCsvTest {

    @Test
    void quotesACellWithACommaOrAQuoteAndDoublesTheQuotes() {
        assertThat(TransactionCsv.text("Coffee, \"large\"")).isEqualTo("\"Coffee, \"\"large\"\"\"");
        assertThat(TransactionCsv.text("two\nlines")).isEqualTo("\"two\nlines\"");
        assertThat(TransactionCsv.text("Lunch")).isEqualTo("Lunch");
        assertThat(TransactionCsv.text(null)).isEmpty();
    }

    @Test
    void keepsAFormulaFromRunningInASpreadsheet() {
        assertThat(TransactionCsv.text("=1+1")).isEqualTo("'=1+1");
        assertThat(TransactionCsv.text("+62 812")).isEqualTo("'+62 812");
        assertThat(TransactionCsv.text("-5")).isEqualTo("'-5");
        assertThat(TransactionCsv.text("@SUM(A1)")).isEqualTo("'@SUM(A1)");
    }
}
