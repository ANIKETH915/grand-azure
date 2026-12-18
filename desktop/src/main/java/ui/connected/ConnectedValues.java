package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

/** Shared value presentation, date/range checks and password form helpers. */
final class ConnectedValues {
    private ConnectedValues() {}

    static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT);

    static final int SNAPSHOT_LIMIT = 250;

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
        return LocalDate.now(ZoneId.of("Asia/Kolkata"));
    }

    static String displayDate(String s) {
        try {
            return LocalDate.parse(s).format(DISPLAY_DATE);
        } catch (java.time.DateTimeException e) {
            return s;
        }
    }

    static boolean due(JsonObject o, String key, LocalDate d) {
        return val(o, key).equals(d.toString());
    }

    static long count(List<JsonObject> rows, String key, String value) {
        return rows.stream().filter(o -> val(o, key).equals(value)).count();
    }

    static String displayTimestamp(String value) {
        try {
            return java.time.Instant.parse(value).atZone(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss 'IST'"));
        } catch (java.time.DateTimeException ex) {
            return value;
        }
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

    static LocalDate parseDate(String input) {
        String s = input.strip();
        return s.contains("/") ? LocalDate.parse(s, DISPLAY_DATE) : LocalDate.parse(s);
    }

    static StayQuery stayQuery(String in, String out, String count) {
        LocalDate a = parseDate(in), b = parseDate(out), d = today();
        int n = Integer.parseInt(count.strip());
        if (a.isBefore(d) || a.isAfter(d.plusYears(2)) || !b.isAfter(a) || b.isAfter(a.plusDays(30)) || n<1 || n> 20) throw new IllegalArgumentException();
        return new StayQuery(a, b, n);
    }
}
