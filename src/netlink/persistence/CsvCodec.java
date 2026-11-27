// Role: RFC 4180 CSV encoding and parsing for the NetLink data files.
// Inputs: A list of field values to format, or one CSV line to parse.
// Output: A CSV line with quoted/escaped fields, or the parsed field list; PersistenceException on bad quotes.
// Threats: Unbalanced quotes silently swallowing the rest of a row, quotes inside quoted fields, leading/trailing spaces lost.
// Stack: java.lang.String, java.util.ArrayList, java.util.List, netlink.exception.PersistenceException
package netlink.persistence;

import java.util.ArrayList;
import java.util.List;

import netlink.exception.PersistenceException;

public final class CsvCodec {

    private CsvCodec() {
    }

    public static String format(List<String> fields) throws PersistenceException {
        if (fields == null) {
            throw new PersistenceException("csv fields must not be null");
        }
        StringBuilder line = new StringBuilder();
        for (int index = 0; index < fields.size(); index++) {
            if (index > 0) {
                line.append(',');
            }
            line.append(escape(fields.get(index)));
        }
        return line.toString();
    }

    private static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0
                || Character.isWhitespace(value.charAt(0))
                || Character.isWhitespace(value.charAt(value.length() - 1));
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public static List<String> parse(String line) throws PersistenceException {
        if (line == null) {
            throw new PersistenceException("csv line must not be null");
        }
        List<String> fields = new ArrayList<>();
        int index = 0;
        int length = line.length();
        while (true) {
            if (index < length && line.charAt(index) == '"') {
                index++;
                StringBuilder field = new StringBuilder();
                boolean closed = false;
                while (index < length) {
                    char current = line.charAt(index);
                    if (current == '"') {
                        if (index + 1 < length && line.charAt(index + 1) == '"') {
                            field.append('"');
                            index += 2;
                        } else {
                            index++;
                            closed = true;
                            break;
                        }
                    } else {
                        field.append(current);
                        index++;
                    }
                }
                if (!closed) {
                    throw new PersistenceException("unbalanced quote in csv line: " + line);
                }
                fields.add(field.toString());
                if (index == length) {
                    break;
                }
                if (line.charAt(index) != ',') {
                    throw new PersistenceException("unexpected character after a quoted field: " + line);
                }
                index++;
            } else {
                int start = index;
                while (index < length && line.charAt(index) != ',') {
                    index++;
                }
                fields.add(line.substring(start, index));
                if (index == length) {
                    break;
                }
                index++;
            }
        }
        return List.copyOf(fields);
    }
}
