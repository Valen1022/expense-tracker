package io.github.valen1022.expensetracker.transaction;

import java.util.List;

/** One month as CSV (RFC 4180): comma separated, CRLF line ends, quotes only where a cell needs them. */
final class TransactionCsv {

    /** Tells Excel the file is UTF-8, so notes outside ASCII open correctly. */
    private static final String BOM = "\uFEFF";

    private TransactionCsv() {
    }

    static String of(List<TransactionResponse> rows) {
        StringBuilder csv = new StringBuilder(BOM).append("date,type,category,amount,note\r\n");
        for (TransactionResponse row : rows) {
            csv.append(row.transactionDate()).append(',')
                    .append(row.type()).append(',')
                    .append(text(row.categoryName())).append(',')
                    .append(row.amount().toPlainString()).append(',')
                    .append(text(row.note())).append("\r\n");
        }
        return csv.toString();
    }

    /**
     * A cell typed by a person. One that starts like a formula gets an apostrophe in front, so a spreadsheet shows
     * it as text and never runs it.
     */
    static String text(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String safe = "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        if (safe.indexOf(',') < 0 && safe.indexOf('"') < 0 && safe.indexOf('\n') < 0 && safe.indexOf('\r') < 0) {
            return safe;
        }
        return '"' + safe.replace("\"", "\"\"") + '"';
    }
}
