package com.grandazure.backend.service.operations;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.regex.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Lays out the stored invoice text as a paginated A4 PDF, without a PDF library. Every page is one JPEG,
 * so names in any script print with the server's fonts; the web app shows those same page images.
 * The stored text is the record and is never changed: a line this class does not know is printed as it is.
 */
final class InvoiceDocument {
    /** Layout units (A4 at 150 dpi); pages are drawn at SCALE times that. */
    private static final int W = 1240, H = 1754, M = 84, RIGHT = W - M, BOTTOM = H - 110;
    private static final double SCALE = 1.6;
    private static final Color NAVY = new Color(0x0F2942), GOLD = new Color(0xB8862D), INK = new Color(0x1B2733), SOFT = new Color(0x5A6673), RULE = new Color(0xDDD5C4), IVORY = new Color(0xFAF7F0);
    private static final Font BODY = font(Font.PLAIN, 21), BOLD = font(Font.BOLD, 21), SMALL = font(Font.PLAIN, 18), LABEL = font(Font.BOLD, 16);
    /** Right edges of the money columns. */
    private static final int[] COLUMNS = {630, 765, 930, RIGHT};
    private static final Pattern ITEM = Pattern.compile(" {2}Gross INR (\\S+) \\| Discount INR (\\S+) \\| Tax (\\S+)%: INR (\\S+) \\| Total INR (\\S+)");
    private static final Pattern MONEY_LINE = Pattern.compile("([A-Z_]+) \\| INR (\\S+) \\| (\\d{4}-\\d\\d-\\d\\d) (\\d\\d:\\d\\d)(?::[\\d.]+)?( IST)?(?: \\| Ref (.*))?");
    private static final Pattern TOTAL = Pattern.compile("(Subtotal|Discount|Tax|Total|Payments|Refunds|Balance): INR (\\S+)");
    private static final Pattern STAY = Pattern.compile("Stay: (\\d{4}-\\d\\d-\\d\\d) to (\\d{4}-\\d\\d-\\d\\d)");
    private static final Pattern ROOM_ITEM = Pattern.compile("(Room .*) \\| (\\d{4}-\\d\\d-\\d\\d) to (\\d{4}-\\d\\d-\\d\\d)");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH), TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);
    /** The G and A of the hotel crest, as on the web app, on a 100 by 100 grid. */
    private static final String MONOGRAM = "M47.1 31.7Q49.3 31.7 50.7 32.3Q52 33 53.2 33.8Q53.6 34.1 53.8 34.1Q54.4 34.1 54.6 32.1H55.4Q55.3 33.4 55.3 35."
            + "2Q55.3 36.9 55.3 39.9H54.5Q54.3 38.3 53.9 36.9Q53.5 35.6 52.6 34.6Q51.7 33.5 50.3 32.9Q48.8 32.4 47.3 32.4Q45."
            + "6 32.4 44.3 33.2Q43 34.1 42.1 35.6Q41.2 37.2 40.7 39.3Q40.2 41.3 40.2 43.9Q40.2 49.8 42 52.5Q43.9 55.3 47.6 55"
            + ".3Q48.6 55.3 49.4 55Q50.2 54.7 50.6 54.4Q51.2 54 51.4 53.6Q51.5 53.2 51.5 52.6V49.4Q51.5 48 51.3 47.3Q51 46.6 "
            + "50.3 46.4Q49.6 46.2 48.2 46.1V45.5Q48.8 45.5 49.7 45.5Q50.5 45.5 51.5 45.6Q52.4 45.6 53.2 45.6Q54.4 45.6 55.3 "
            + "45.5Q56.3 45.5 57 45.5V46.1Q56.3 46.2 55.9 46.4Q55.6 46.6 55.4 47.2Q55.3 47.7 55.3 49V55.5H54.7Q54.6 54.9 54.4"
            + " 54.3Q54.2 53.6 53.8 53.6Q53.5 53.6 53.3 53.7Q53 53.8 52.4 54.2Q51.3 55 50 55.5Q48.8 56 47.2 56Q43.7 56 41.2 5"
            + "4.6Q38.7 53.2 37.4 50.5Q36.1 47.9 36.1 44.2Q36.1 40.3 37.5 37.5Q38.9 34.7 41.4 33.2Q43.9 31.7 47.1 31.7ZM55.7 "
            + "42 63.7 62.7Q64.2 64 64.8 64.4Q65.4 64.8 65.9 64.8V65.5Q65.1 65.4 64.1 65.4Q63 65.4 61.9 65.4Q60.5 65.4 59.3 6"
            + "5.4Q58.1 65.4 57.4 65.5V64.8Q59.1 64.8 59.5 64.3Q60 63.8 59.3 62.1L53.4 46L53.9 45.4L48.4 59.8Q47.8 61.2 47.7 "
            + "62.2Q47.6 63.2 47.9 63.8Q48.2 64.3 48.9 64.6Q49.5 64.8 50.6 64.8V65.5Q49.6 65.4 48.6 65.4Q47.6 65.4 46.7 65.4Q"
            + "45.9 65.4 45.3 65.4Q44.7 65.4 44.2 65.5V64.8Q44.9 64.7 45.6 64Q46.3 63.4 46.9 61.8L54.5 42Q54.8 42 55.1 42Q55."
            + "4 42 55.7 42ZM59.1 56V56.7H49.3L49.6 56Z";

    private record Item(String description, String gross, String discount, String taxPct, String tax, String total) {}
    private record Entry(String kind, String amount, String time, String reference) {}

    private final Map<String, String> facts = new HashMap<>();
    private final List<String> hotel = new ArrayList<>(), notes = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final String number;
    private final List<BufferedImage> pages = new ArrayList<>();
    private Graphics2D g;
    private int y;

    private InvoiceDocument(String number, String text) {
        this.number = number;
        read(text);
    }

    static byte[] render(String number, String text) {
        try {
            var document = new InvoiceDocument(number, text);
            document.draw();
            return pdf(document.pages);
        } catch (IOException e) {
            throw new IllegalStateException("Invoice rendering failed", e);
        }
    }

    // ---- Reading the stored text ----

    private void read(String text) {
        boolean head = true;
        String description = null;
        for (String line : text.split("\\R")) {
            Matcher m;
            if (line.startsWith("Guest invoice / statement")) {
                facts.put("booking", after(line, "Reservation "));
                head = false;
            } else if (head) hotel.add(line);
            else if (line.startsWith("Guest: ")) {
                int room = line.indexOf(" | Room: ");
                facts.put("guest", room < 0 ? line.substring(7) : line.substring(7, room));
                if (room >= 0) facts.put("room", line.substring(room + 9));
            } else if ((m = STAY.matcher(line)).matches()) {
                facts.put("from", m.group(1));
                facts.put("to", m.group(2));
            } else if (line.startsWith("Room Type: ")) {
                for (String part : line.split(" \\| ")) {
                    int colon = part.indexOf(": ");
                    if (colon > 0) facts.put(part.substring(0, colon), part.substring(colon + 2).strip());
                }
            } else if (line.startsWith("Arrived: ") || line.startsWith("Departure: ") || line.startsWith("Early departure: ") || line.startsWith("Issued: ")) {
                facts.put(line.substring(0, line.indexOf(':')), line.substring(line.indexOf(':') + 2));
            } else if ((m = ITEM.matcher(line)).matches() && description != null) {
                items.add(new Item(description, m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)));
                description = null;
            } else if ((m = TOTAL.matcher(line)).matches()) facts.put(m.group(1), m.group(2));
            else if ((m = MONEY_LINE.matcher(line)).matches()) {
                // Older invoices stored UTC times without saying so.
                LocalDateTime at = LocalDateTime.parse(m.group(3) + "T" + m.group(4));
                if (m.group(5) == null) at = at.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.of("Asia/Kolkata")).toLocalDateTime();
                entries.add(new Entry(m.group(1), m.group(2), TIME.format(at) + " IST", m.group(6) == null ? "" : m.group(6)));
            } else if (!line.isBlank()) {
                if (description != null) notes.add(description);
                description = line;
            }
        }
        if (description != null) notes.add(description);
    }

    private static String after(String line, String mark) {
        int at = line.indexOf(mark);
        return at < 0 ? "" : line.substring(at + mark.length());
    }

    private String fact(String key) {
        return facts.getOrDefault(key, "");
    }

    private static String day(String iso) {
        try {
            return DAY.format(LocalDate.parse(iso.length() > 10 ? iso.substring(0, 10) : iso));
        } catch (DateTimeException ex) {
            return iso;
        }
    }

    /** 1234567.5 becomes the Indian grouping, 12,34,567.50, with the rupee sign when the font has one. */
    private static String money(String raw) {
        BigDecimal n;
        try {
            n = new BigDecimal(raw).setScale(2, java.math.RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return raw;
        }
        String[] parts = n.abs().toPlainString().split("\\.");
        String whole = parts[0];
        if (whole.length() > 3) whole = whole.substring(0, whole.length() - 3).replaceAll("(?<=\\d)(?=(\\d\\d)+$)", ",") + "," + whole.substring(whole.length() - 3);
        return (n.signum() < 0 ? "-" : "") + (BODY.canDisplay('\u20B9') ? "\u20B9" : "Rs ") + whole + "." + parts[1];
    }

    private static BigDecimal value(String raw) {
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private static String words(String code) {
        if (code.length() <= 3) return code;
        String s = code.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---- Drawing ----

    private void draw() {
        newPage();
        parties();
        items();
        totals();
        entries();
        notes();
        for (int i = 0; i < pages.size(); i++) {
            begin(pages.get(i));
            g.setColor(RULE);
            g.fillRect(M, H - 78, RIGHT - M, 1);
            put("Computer-generated invoice. No signature is needed.", SMALL, SOFT, M, H - 46);
            right("Page " + (i + 1) + " of " + pages.size(), SMALL, SOFT, RIGHT, H - 46);
        }
        g.dispose();
    }

    private void begin(BufferedImage page) {
        if (g != null) g.dispose();
        g = page.createGraphics();
        g.scale(SCALE, SCALE);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    private void newPage() {
        var page = new BufferedImage((int) (W * SCALE), (int) (H * SCALE), BufferedImage.TYPE_INT_RGB);
        pages.add(page);
        begin(page);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, W, H);
        g.setColor(NAVY);
        g.fillRect(0, 0, W, 12);
        if (pages.size() > 1) {
            put("GRAND AZURE", serif(24), NAVY, M, 70);
            right(number + ", continued", SMALL, SOFT, RIGHT, 70);
            g.setColor(GOLD);
            g.fillRect(M, 88, RIGHT - M, 2);
            y = 130;
            return;
        }
        crest(M, 54, 96);
        put("GRAND AZURE", serif(38), NAVY, M + 116, 92);
        int line = 122;
        for (String text : hotel) for (String part : wrap(text, SMALL, 540)) {
            put(part, SMALL, SOFT, M + 116, line);
            line += 25;
        }
        right("INVOICE", serif(38), NAVY, RIGHT, 92);
        right(number, BOLD, INK, RIGHT, 124);
        right("Issued " + day(fact("Issued")), SMALL, SOFT, RIGHT, 150);
        y = Math.max(line, 172) + 8;
        g.setColor(GOLD);
        g.fillRect(M, y, RIGHT - M, 3);
        y += 44;
    }

    private void parties() {
        int top = y, third = (RIGHT - M) / 3, width = third - 30;
        int a = block(M, top, width, "GUEST", fact("guest"), fact("Phone"), fact("Email"));
        String nights = "";
        if (!fact("from").isEmpty()) {
            long n = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(fact("from")), LocalDate.parse(fact("to")));
            nights = n + (n == 1 ? " night" : " nights") + " booked";
        }
        int b = block(M + third, top, width, "ROOM", "Room " + fact("room"), words(fact("Room Type")), "Reservation " + fact("booking"));
        var stay = new ArrayList<String>(List.of(day(fact("from")) + " to " + day(fact("to")), nights));
        if (!fact("Arrived").isEmpty()) stay.add("Arrived " + arrived());
        if (!fact("Departure").isEmpty()) stay.add("Left " + day(fact("Departure")));
        if (!fact("Early departure").isEmpty()) stay.add("Left early, " + day(fact("Early departure")));
        int c = block(M + 2 * third, top, width, "STAY", stay.toArray(String[]::new));
        y = Math.max(a, Math.max(b, c)) + 26;
    }

    private String arrived() {
        String raw = fact("Arrived").replace(" IST", "");
        try {
            return TIME.format(LocalDateTime.parse(raw.replace(' ', 'T')));
        } catch (DateTimeException ex) {
            return raw;
        }
    }

    private int block(int x, int top, int width, String title, String... lines) {
        put(title, LABEL, GOLD, x, top);
        int at = top + 32;
        boolean first = true;
        for (String text : lines) {
            if (text.isBlank()) continue;
            for (String part : wrap(text, first ? BOLD : BODY, width)) {
                put(part, first ? BOLD : BODY, first ? NAVY : INK, x, at);
                at += 30;
            }
            first = false;
        }
        return at;
    }

    private void tableHead() {
        g.setColor(NAVY);
        g.fillRect(M, y, RIGHT - M, 44);
        put("DESCRIPTION", LABEL, Color.WHITE, M + 16, y + 28);
        String[] titles = {"AMOUNT", "DISCOUNT", "TAX", "TOTAL"};
        for (int i = 0; i < titles.length; i++) right(titles[i], LABEL, Color.WHITE, COLUMNS[i] - (i == 3 ? 16 : 0), y + 28);
        y += 44;
    }

    private void items() {
        if (items.isEmpty()) return;
        room(150);
        tableHead();
        boolean shade = false;
        for (Item item : items) {
            Matcher m = ROOM_ITEM.matcher(item.description());
            var lines = new ArrayList<String>(wrap(m.matches() ? m.group(1) : item.description(), BODY, 370));
            if (m.matches()) lines.add(day(m.group(2)) + " to " + day(m.group(3)));
            int height = 26 + 28 * Math.max(2, lines.size());
            if (y + height > BOTTOM) {
                newPage();
                tableHead();
                shade = false;
            }
            if (shade) {
                g.setColor(IVORY);
                g.fillRect(M, y, RIGHT - M, height);
            }
            shade = !shade;
            for (int i = 0; i < lines.size(); i++) put(lines.get(i), i > 0 && m.matches() && i == lines.size() - 1 ? SMALL : BODY, i > 0 ? SOFT : INK, M + 16, y + 34 + 28 * i);
            right(money(item.gross()), BODY, INK, COLUMNS[0], y + 34);
            right(value(item.discount()).signum() == 0 ? "-" : money(item.discount()), BODY, INK, COLUMNS[1], y + 34);
            right(money(item.tax()), BODY, INK, COLUMNS[2], y + 34);
            right(value(item.taxPct()).stripTrailingZeros().toPlainString() + "%", SMALL, SOFT, COLUMNS[2], y + 60);
            right(money(item.total()), BOLD, INK, COLUMNS[3] - 16, y + 34);
            y += height;
        }
        g.setColor(RULE);
        g.fillRect(M, y, RIGHT - M, 2);
        y += 20;
    }

    private void totals() {
        if (fact("Total").isEmpty()) return;
        room(330);
        int left = 700;
        row(left, "Charges", fact("Subtotal"), false);
        if (value(fact("Discount")).signum() != 0) row(left, "Discount", "-" + fact("Discount"), false);
        row(left, "Tax", fact("Tax"), false);
        row(left, "Total payable", fact("Total"), true);
        row(left, "Payments received", fact("Payments"), false);
        if (value(fact("Refunds")).signum() != 0) row(left, "Refunded", fact("Refunds"), false);
        boolean settled = value(fact("Balance")).signum() == 0;
        y += 6;
        g.setColor(NAVY);
        g.fillRect(left, y, RIGHT - left, 58);
        put(settled ? "Paid in full" : "Balance due", font(Font.BOLD, 23), Color.WHITE, left + 18, y + 37);
        right(money(fact("Balance")), font(Font.BOLD, 25), new Color(0xE3C383), RIGHT - 16, y + 38);
        y += 100;
    }

    private void row(int left, String name, String amount, boolean strong) {
        if (strong) {
            g.setColor(GOLD);
            g.fillRect(left, y, RIGHT - left, 2);
        }
        put(name, strong ? BOLD : BODY, strong ? NAVY : SOFT, left + 18, y + 30);
        right(money(amount), strong ? BOLD : BODY, INK, RIGHT - 16, y + 30);
        y += 40;
    }

    private void entries() {
        if (entries.isEmpty()) return;
        room(130);
        put("PAYMENTS AND REFUNDS", LABEL, GOLD, M, y);
        y += 14;
        for (Entry entry : entries) {
            boolean refund = "REFUND".equals(entry.kind());
            List<String> reference = wrap(entry.reference(), SMALL, 390);
            int height = 20 + 26 * Math.max(1, reference.size());
            room(height);
            put(entry.time(), BODY, INK, M, y + 30);
            put(words(entry.kind()), BODY, INK, M + 330, y + 30);
            for (int i = 0; i < reference.size(); i++) put(reference.get(i), SMALL, SOFT, M + 510, y + 30 + 26 * i);
            right((refund ? "-" : "") + money(entry.amount()), BOLD, INK, RIGHT - 16, y + 30);
            y += height;
            g.setColor(RULE);
            g.fillRect(M, y, RIGHT - M, 1);
        }
        y += 40;
    }

    private void notes() {
        for (String note : notes) for (String part : wrap(note, BODY, RIGHT - M)) {
            room(30);
            put(part, BODY, INK, M, y + 24);
            y += 30;
        }
    }

    /** Starts a new page unless this much height is left. */
    private void room(int height) {
        if (y + height > BOTTOM) newPage();
    }

    private void crest(int x, int top, int size) {
        AffineTransform before = g.getTransform();
        g.translate(x, top);
        g.scale(size / 80.0, size / 80.0);
        g.translate(-10, -10);
        var shield = new Path2D.Double();
        shield.moveTo(20, 20);
        shield.quadTo(37, 21.5, 50, 12);
        shield.quadTo(63, 21.5, 80, 20);
        shield.lineTo(80, 55);
        shield.quadTo(80, 77, 50, 89);
        shield.quadTo(20, 77, 20, 55);
        shield.closePath();
        g.setColor(NAVY);
        g.fill(shield);
        g.setColor(GOLD);
        g.setStroke(new BasicStroke(2f));
        g.draw(shield);
        g.setColor(new Color(0xE3C383));
        g.fill(path(MONOGRAM));
        g.setTransform(before);
    }

    /** Reads the few absolute SVG commands the monogram uses: M, L, H, V, Q and Z. */
    private static Path2D path(String data) {
        var path = new Path2D.Double(Path2D.WIND_NON_ZERO);
        double x = 0, y = 0;
        Matcher m = Pattern.compile("([MLHVQZ])([^MLHVQZ]*)").matcher(data);
        while (m.find()) {
            double[] n = Arrays.stream(m.group(2).strip().split("[ ,]+")).filter(t -> !t.isEmpty()).mapToDouble(Double::parseDouble).toArray();
            char c = m.group(1).charAt(0);
            if (c == 'Z') {
                path.closePath();
                continue;
            }
            int step = c == 'Q' ? 4 : c == 'H' || c == 'V' ? 1 : 2;
            for (int i = 0; i < n.length; i += step) {
                if (c == 'H') x = n[i];
                else if (c == 'V') y = n[i];
                else {
                    x = n[i + step - 2];
                    y = n[i + step - 1];
                }
                if (c == 'M' && i == 0) path.moveTo(x, y);
                else if (c == 'Q') path.quadTo(n[i], n[i + 1], x, y);
                else path.lineTo(x, y);
            }
        }
        return path;
    }

    private static Font font(int style, int size) {
        return new Font(Font.SANS_SERIF, style, size);
    }

    /** The font itself or, for a name in a script it lacks, an installed font that has every letter. */
    private static Font fit(String text, Font font) {
        if (font.canDisplayUpTo(text) < 0) return font;
        for (String family : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            Font other = new Font(family, font.getStyle(), font.getSize());
            if (other.canDisplayUpTo(text) < 0) return other;
        }
        return font;
    }

    private static Font serif(int size) {
        return new Font(Font.SERIF, Font.BOLD, size);
    }

    private void put(String text, Font font, Color color, int x, int baseline) {
        g.setFont(fit(text, font));
        g.setColor(color);
        g.drawString(text, x, baseline);
    }

    private void right(String text, Font font, Color color, int edge, int baseline) {
        put(text, font, color, edge - g.getFontMetrics(fit(text, font)).stringWidth(text), baseline);
    }

    private List<String> wrap(String text, Font font, int width) {
        FontMetrics fm = g.getFontMetrics(fit(text, font));
        var lines = new ArrayList<String>();
        String remaining = text;
        while (fm.stringWidth(remaining) > width) {
            int end = remaining.offsetByCodePoints(0, 1);
            while (end < remaining.length()) {
                int next = remaining.offsetByCodePoints(end, 1);
                if (fm.stringWidth(remaining.substring(0, next)) > width) break;
                end = next;
            }
            int space = remaining.lastIndexOf(' ', end);
            if (space > 0) end = space;
            lines.add(remaining.substring(0, end));
            remaining = remaining.substring(end).stripLeading();
        }
        if (!remaining.isEmpty()) lines.add(remaining);
        return lines;
    }

    // ---- PDF file ----

    private static byte[] jpeg(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        var out = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(out)) {
            ImageWriteParam settings = writer.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(0.9f);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), settings);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static byte[] pdf(List<BufferedImage> pages) throws IOException {
        int count = pages.size();
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        offsets.add(0);
        ascii(pdf, "%PDF-1.4\n");
        obj(pdf, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>");
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i<count; i++) kids.append(3 + i * 3).append(" 0 R ");
        obj(pdf, offsets, 2, "<< /Type /Pages /Count " + count + " /Kids [" + kids + "] >>");
        for (int i = 0; i<count; i++) {
            int n = 3 + i * 3;
            obj(pdf, offsets, n, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595.28 841.89] /Resources << /XObject << /Im0 " + (n + 1) + " 0 R >> >> /Contents " + (n + 2) + " 0 R >>");
            stream(pdf, offsets, n + 1, "/Type /XObject /Subtype /Image /Width " + pages.get(i).getWidth() + " /Height " + pages.get(i).getHeight() + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", jpeg(pages.get(i)));
            stream(pdf, offsets, n + 2, "", "q 595.28 0 0 841.89 0 0 cm /Im0 Do Q\n".getBytes(StandardCharsets.US_ASCII));
        }
        int xref = pdf.size();
        ascii(pdf, "xref\n0 " + offsets.size() + "\n0000000000 65535 f \n");
        for (int i = 1; i<offsets.size(); i++) ascii(pdf, String.format(java.util.Locale.ROOT, "%010d 00000 n \n", offsets.get(i)));
        ascii(pdf, "trailer\n<< /Size " + offsets.size() + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
        return pdf.toByteArray();
    }
    private static void ascii(ByteArrayOutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.US_ASCII));
    }
    private static void obj(ByteArrayOutputStream out, List<Integer> offsets, int n, String body) throws IOException {
        offsets.add(out.size());
        ascii(out, n + " 0 obj\n" + body + "\nendobj\n");
    }
    private static void stream(ByteArrayOutputStream out, List<Integer> offsets, int n, String fields, byte[] body) throws IOException {
        offsets.add(out.size());
        ascii(out, n + " 0 obj\n<< " + fields + " /Length " + body.length + " >>\nstream\n");
        out.write(body);
        ascii(out, "\nendstream\nendobj\n");
    }
}
