package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/** How dates, money and states are written, and the checks a form makes before it asks the server. */
final class ConnectedValues {
    private ConnectedValues() {}

    static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    private static final List<DateTimeFormatter> TYPED_DATES = List.of(DISPLAY_DATE, DateTimeFormatter.ISO_LOCAL_DATE, typed("d/M/uuuu"), typed("d-M-uuuu"));
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    static final ZoneId HOTEL_ZONE = ZoneId.of("Asia/Kolkata");

    static String val(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    static String money(String s) {
        try {
            String plain = new BigDecimal(s).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
            boolean negative = plain.startsWith("-");
            if (negative) plain = plain.substring(1);
            int dot = plain.indexOf('.');
            String integer = plain.substring(0, dot), fraction = plain.substring(dot);
            String grouped = integer;
            if (integer.length()> 3) {
                int split = integer.length() - 3;
                grouped = integer.substring(split);
                while (split> 0) {
                    int start = Math.max(0, split - 2);
                    grouped = integer.substring(start, split) + "," + grouped;
                    split = start;
                }
            }
            return(negative ? "−" : "") + "₹" + grouped + fraction;
        } catch (NumberFormatException e) {
            return "—";
        }
    }

    static LocalDate today() {
        return LocalDate.now(HOTEL_ZONE);
    }

    static String displayDate(String s) {
        try {
            return LocalDate.parse(s).format(DISPLAY_DATE);
        } catch (java.time.DateTimeException e) {
            return s;
        }
    }

    /** When something happened, on the hotel's clock. */
    static String displayTimestamp(String value) {
        ZonedDateTime at = moment(value);
        return at == null ? value : at.format(DISPLAY_DATE) + ", " + at.format(CLOCK).toLowerCase(Locale.ENGLISH);
    }

    static String clock(ZonedDateTime at) { return at.format(CLOCK).toLowerCase(Locale.ENGLISH); }

    /** Sign-ins and staff records arrive as ISO times, hotel operations as "22/12/2026 14:05:09 IST". */
    static ZonedDateTime moment(String value) {
        var ist = java.util.regex.Pattern.compile("(\\d{2})/(\\d{2})/(\\d{4}) (\\d{2}:\\d{2}:\\d{2}) IST").matcher(value);
        if (ist.matches()) value = ist.group(3) + "-" + ist.group(2) + "-" + ist.group(1) + "T" + ist.group(4) + "+05:30";
        try {
            return OffsetDateTime.parse(value.replaceFirst("([+-]\\d{2})(\\d{2})$", "$1:$2")).atZoneSameInstant(HOTEL_ZONE);
        } catch (java.time.DateTimeException ex) {
            return null;
        }
    }

    /** Money without paise when there are none, as people say it. */
    static String rupees(String amount) {
        String full = money(amount);
        return full.endsWith(".00") ? full.substring(0, full.length() - 3) : full;
    }

    static String rupees(BigDecimal amount) { return rupees(amount.toPlainString()); }

    static BigDecimal number(JsonObject o, String key) {
        String v = val(o, key);
        return v.isEmpty() ? BigDecimal.ZERO : new BigDecimal(v);
    }

    static long whole(JsonObject o, String key) { return number(o, key).longValue(); }

    static LocalDate day(JsonObject o, String key) { return LocalDate.parse(val(o, key)); }

    static String nights(String from, String to) { return many(ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to)), "night"); }

    static String many(long n, String thing) { return n + " " + thing + (n == 1 ? "" : "s"); }

    /** Repeats the month or year only when the two dates differ: 22 – 24 Dec 2026. */
    static String stay(String from, String to) {
        LocalDate a = LocalDate.parse(from), b = LocalDate.parse(to);
        String until = " – " + b.format(DISPLAY_DATE);
        if (a.getYear() != b.getYear()) return a.format(DISPLAY_DATE) + until;
        return (a.getMonth() == b.getMonth() ? String.valueOf(a.getDayOfMonth()) : a.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))) + until;
    }

    static String weekday(LocalDate d) { return d.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH); }

    /** LUXURY_SUITE becomes Luxury suite. */
    static String readable(String code) {
        String s = code.replace('_', ' ').toLowerCase(Locale.ENGLISH);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String method(String code) { return code.equals("UPI") ? code : readable(code); }

    /** Bill lines arrive as "Room 102 | 2026-12-20 to 2026-12-22". */
    static String billLine(String text) {
        var m = java.util.regex.Pattern.compile("\\s*\\|?\\s*(\\d{4}-\\d{2}-\\d{2}) to (\\d{4}-\\d{2}-\\d{2})").matcher(text);
        return m.find() ? text.substring(0, m.start()) + ", " + stay(m.group(1), m.group(2)) + text.substring(m.end()) : text;
    }

    /** A form's mistake, in words for the person filling it in. */
    static final class Mistake extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        Mistake(String message) { super(message); }
    }

    static String needed(JTextField field, String complaint) {
        String s = field.getText().strip();
        if (s.isEmpty()) throw new Mistake(complaint);
        return s;
    }

    static BigDecimal amount(JTextField field, String least, String most, String complaint) {
        try {
            BigDecimal n = new BigDecimal(field.getText().strip().replace(",", ""));
            if (n.stripTrailingZeros().scale() <= 2 && n.compareTo(new BigDecimal(least)) >= 0 && n.compareTo(new BigDecimal(most)) <= 0) return n;
        } catch (NumberFormatException ignored) {
            // Falls through to the complaint.
        }
        throw new Mistake(complaint);
    }

    static int count(JTextField field, int least, int most, String complaint) {
        try {
            int n = Integer.parseInt(field.getText().strip());
            if (n >= least && n <= most) return n;
        } catch (NumberFormatException ignored) {
            // Falls through to the complaint.
        }
        throw new Mistake(complaint);
    }

    /** The server's own rules for a new stay, checked before asking it. */
    static void checkStay(LocalDate in, LocalDate out) {
        if (in.isBefore(today())) throw new Mistake("Arrival can't be in the past.");
        if (in.isAfter(today().plusYears(2))) throw new Mistake("Bookings open two years ahead.");
        if (!out.isAfter(in)) throw new Mistake("Departure must be after arrival.");
        if (out.isAfter(in.plusDays(30))) throw new Mistake("A stay can be up to 30 nights.");
    }

    static void wipe(char[]... values) {
        for (char[] value : values) if (value != null) java.util.Arrays.fill(value, '\0');
    }

    static boolean validNewPassword(char[] value) {
        if (value == null || value.length == 0) return false;
        int codePoints = Character.codePointCount(value, 0, value.length);
        boolean allBlank = true;
        for (int i = 0; i < value.length; ) {
            int cp = Character.codePointAt(value, i);
            if (Character.isISOControl(cp)) return false;
            if (!Character.isWhitespace(cp)) allBlank = false;
            i += Character.charCount(cp);
        }
        if (allBlank || codePoints < 12) return false;
        try {
            java.nio.ByteBuffer encoded = java.nio.charset.StandardCharsets.UTF_8.newEncoder()
                    .encode(java.nio.CharBuffer.wrap(value));
            int len = encoded.remaining();
            java.util.Arrays.fill(encoded.array(), (byte) 0);
            return len <= 72;
        } catch (java.nio.charset.CharacterCodingException ex) {
            return false;
        }
    }

    static void clearSecrets(JPasswordField... fields) {
        for (JPasswordField field : fields) field.setText("");
    }

    static String optionalText(JTextField field) {
        String value = field.getText().strip();
        return value.isEmpty() ? null : value;
    }

    /** Reads 24 Dec 2026, 24/12/2026, 24-12-2026 or 2026-12-24. */
    static LocalDate parseDate(String input) {
        for (DateTimeFormatter format : TYPED_DATES) {
            try {
                return LocalDate.parse(input.strip(), format);
            } catch (java.time.DateTimeException ignored) {
                // Try the next way of writing it.
            }
        }
        throw new Mistake("Write the date like " + today().format(DISPLAY_DATE) + ".");
    }

    private static DateTimeFormatter typed(String pattern) { return DateTimeFormatter.ofPattern(pattern).withResolverStyle(ResolverStyle.STRICT); }
}
