// Role: Renders ASCII tables with content-sized columns and formats money as "Rs 0.00".
// Inputs: Header labels, row cell lists, and BigDecimal values.
// Output: A printable table string; "(none)" for empty tables; always ASCII.
// Threats: Misaligned columns with wide/narrow values, non-ASCII glyphs, scale drift in money, ragged rows.
// Stack: java.math.BigDecimal, java.math.RoundingMode, java.util.List
package netlink.ui;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public final class TableFormatter {

    private TableFormatter() {
    }

    public static String money(BigDecimal amount) {
        if (amount == null) {
            return "Rs --";
        }
        return "Rs " + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    public static String format(List<String> headers, List<List<String>> rows) {
        if (headers == null || rows == null) {
            throw new IllegalArgumentException("a table needs headers and rows");
        }
        int columns = headers.size();
        int[] widths = new int[columns];
        for (int index = 0; index < columns; index++) {
            widths[index] = headers.get(index).length();
        }
        for (List<String> row : rows) {
            if (row.size() != columns) {
                throw new IllegalArgumentException("row width does not match the header width");
            }
            for (int index = 0; index < columns; index++) {
                widths[index] = Math.max(widths[index], row.get(index).length());
            }
        }

        StringBuilder table = new StringBuilder();
        appendRow(table, headers, widths);
        appendSeparator(table, widths);
        if (rows.isEmpty()) {
            table.append("(none)\n");
        } else {
            for (List<String> row : rows) {
                appendRow(table, row, widths);
            }
        }
        return table.toString();
    }

    private static void appendRow(StringBuilder table, List<String> cells, int[] widths) {
        for (int index = 0; index < widths.length; index++) {
            String cell = cells.get(index);
            table.append(cell);
            for (int pad = cell.length(); pad < widths[index]; pad++) {
                table.append(' ');
            }
            if (index < widths.length - 1) {
                table.append(" | ");
            }
        }
        table.append('\n');
    }

    private static void appendSeparator(StringBuilder table, int[] widths) {
        for (int index = 0; index < widths.length; index++) {
            for (int dash = 0; dash < widths[index]; dash++) {
                table.append('-');
            }
            if (index < widths.length - 1) {
                table.append("-+-");
            }
        }
        table.append('\n');
    }
}
