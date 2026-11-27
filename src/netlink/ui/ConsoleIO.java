// Role: Validating console input/output: numbers, ranges, choices, date-times, amounts and secrets.
// Inputs: An InputStream and PrintStream, plus prompts; a default LocalDateTime for blank input.
// Output: Sanitized strings and parsed values; one-line messages on invalid input; QuitSignal on EOF.
// Threats: Infinite re-prompt loops on closed stdin, control characters in names, sub-paisa amounts, echoed secrets.
// Stack: java.io.BufferedReader, java.io.Console, java.io.IOException, java.io.InputStream, java.io.InputStreamReader, java.io.PrintStream, java.math.BigDecimal, java.nio.charset.StandardCharsets, java.time.LocalDateTime, java.time.format.DateTimeFormatter, java.time.format.DateTimeParseException
package netlink.ui;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class ConsoleIO {

    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final BufferedReader reader;
    private final PrintStream out;

    public ConsoleIO(InputStream in, PrintStream out) {
        if (in == null || out == null) {
            throw new IllegalArgumentException("console IO needs an input and an output stream");
        }
        this.reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        this.out = out;
    }

    public void println(String text) {
        out.println(text);
    }

    public void println() {
        out.println();
    }

    /** Reads one line, stripping control characters; throws QuitSignal at EOF. */
    public String readLine(String prompt) {
        out.print(prompt);
        out.flush();
        String line;
        try {
            line = reader.readLine();
        } catch (IOException failure) {
            throw new QuitSignal();
        }
        if (line == null) {
            throw new QuitSignal();
        }
        StringBuilder clean = new StringBuilder();
        for (char character : line.toCharArray()) {
            if (!Character.isISOControl(character)) {
                clean.append(character);
            }
        }
        return clean.toString().trim();
    }

    public int readInt(String prompt, int min, int max) {
        while (true) {
            String line = readLine(prompt);
            try {
                int value = Integer.parseInt(line);
                if (value < min || value > max) {
                    println("Enter a number between " + min + " and " + max + ".");
                    continue;
                }
                return value;
            } catch (NumberFormatException invalid) {
                println("Enter a number between " + min + " and " + max + ".");
            }
        }
    }

    public String readChoice(String prompt, String... allowed) {
        while (true) {
            String line = readLine(prompt);
            for (String option : allowed) {
                if (option.equalsIgnoreCase(line)) {
                    return option.toLowerCase();
                }
            }
            println("Enter one of: " + String.join(", ", allowed) + ".");
        }
    }

    /** Blank input returns the supplied default; invalid input re-prompts. */
    public LocalDateTime readDateTime(String prompt, LocalDateTime fallback) {
        String suffix = fallback == null ? "" : " [" + DATE_TIME.format(fallback) + "]";
        while (true) {
            String line = readLine(prompt + suffix + ": ");
            if (line.isEmpty()) {
                if (fallback != null) {
                    return fallback;
                }
                println("Enter a date and time as yyyy-MM-dd HH:mm.");
                continue;
            }
            try {
                return LocalDateTime.parse(line, DATE_TIME);
            } catch (DateTimeParseException invalid) {
                println("Enter a date and time as yyyy-MM-dd HH:mm.");
            }
        }
    }

    public BigDecimal readAmount(String prompt) {
        while (true) {
            String line = readLine(prompt);
            try {
                BigDecimal amount = new BigDecimal(line);
                if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
                    println("Enter a positive amount with at most 2 decimals.");
                    continue;
                }
                return amount;
            } catch (NumberFormatException invalid) {
                println("Enter a positive amount with at most 2 decimals.");
            }
        }
    }

    /** Never echoed: uses the console password reader when attached, otherwise a silent line read. */
    public String readSecret(String prompt) {
        Console console = System.console();
        if (console != null) {
            out.print(prompt);
            out.flush();
            char[] secret = console.readPassword();
            if (secret == null) {
                throw new QuitSignal();
            }
            return new String(secret).trim();
        }
        return readLine(prompt);
    }
}
