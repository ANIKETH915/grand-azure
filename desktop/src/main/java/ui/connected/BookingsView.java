package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.JsonObject;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Front desk: every booking, those arriving, staying and leaving, and the room calendar. The server does the filtering. */
final class BookingsView extends Page {
    private static final String[] TABS = {"All bookings", "Arriving", "Staying now", "Leaving", "Past stays"};

    private final Tabs tabs = new Tabs(0, this::tab, TABS);
    private final Toggle views = new Toggle(0, this::view, "List", "Calendar");
    private final DateBox from = new DateBox(null, true), to = new DateBox(null, true);
    private final Pick status = new Pick("", "", "Any", "CONFIRMED", "Confirmed", "CHECKED_IN", "Checked in", "CHECKED_OUT", "Checked out", "CANCELLED", "Cancelled");
    private final Pick paid = new Pick("", "", "Any", "PENDING", "Not paid", "PARTIAL", "Part paid", "PAID", "Paid", "REFUNDED", "Refunded");
    private final JPanel tools = flow(10), statusBox = filter("Status", status);
    private JTextField find;
    private String query = "", chosen = "";
    private int tab, offset;
    private boolean calendar;
    private LocalDate week = today();
    private int days = 14;
    private Slice list;

    BookingsView(ConnectedWorkspace desk) {
        super(desk);
        tabs.choose(0);
        find = search("Guest, room or booking number", "", 330, this::look);
        tools.add(find);
        tools.add(filter("From", from.onChange(this::first)));
        tools.add(filter("Until", to.onChange(this::first)));
        tools.add(statusBox);
        tools.add(filter("Payment", paid.onPick(p -> first())));
        status.onPick(s -> first());
        head.add(title("Front desk", 33));
        head.add(tabLine(tabs, views, refreshLink()));
        head.add(messages());
        head.add(tools);
        body(padded(stack(0, waiting(7)), 0, 29, 0, 29));
    }

    @Override void show(String what) {
        if (what.startsWith("booking:")) chosen = what.substring(8);
        if (what.startsWith("tab:")) { tab = Integer.parseInt(what.substring(4)); tabs.choose(tab); statusBox.setVisible(tab == 0); return; }
        query = what.startsWith("booking:") ? "#" + chosen : what;
        find.setText(query);
    }

    private void look(String q) {
        if (q.equals(query)) return;
        query = q;
        first();
    }

    private void first() { offset = 0; load(); }

    private void tab(int i) {
        tab = i;
        chosen = "";
        tabs.choose(i);
        statusBox.setVisible(i == 0);
        first();
    }

    private void view(int i) {
        calendar = i == 1;
        tools.setVisible(!calendar);
        if (calendar) loadCalendar(); else load();
    }

    /**
     * What each tab means to the server. Arriving is every confirmed booking whose day has come, however old the
     * booking is, so a guest is found on a later page and never lost behind newer bookings.
     */
    static Map<String, String> scope(int tab, LocalDate today) {
        return switch (tab) {
            case 1 -> pairs("status", "CONFIRMED", "to", today.toString());
            case 2 -> pairs("status", "CHECKED_IN");
            case 3 -> pairs("status", "CHECKED_IN", "checkOutBy", today.toString());
            case 4 -> pairs("status", "CHECKED_OUT");
            default -> new LinkedHashMap<>();
        };
    }

    private Map<String, String> filters() {
        Map<String, String> f = scope(tab, today());
        LocalDate a = from.date(), b = to.date();
        if (a != null && b != null && b.isBefore(a)) throw new Mistake("The end date is before the start date.");
        f.putAll(looking(query));
        if (a != null) f.put("from", a.toString());
        // Arriving already ends today; an earlier end narrows it further.
        if (b != null && (!f.containsKey("to") || b.isBefore(LocalDate.parse(f.get("to"))))) f.put("to", b.toString());
        if (tab == 0 && !status.value().isEmpty()) f.put("status", status.value());
        if (!paid.value().isEmpty()) f.put("paymentStatus", paid.value());
        return f;
    }

    @Override void refresh() {
        fetch("counts", () -> {
            int[] n = new int[TABS.length];
            for (int i = 0; i < n.length; i++) n[i] = (int) whole(rows("folios-count", scope(i, today())).get(0), "total");
            return n;
        }, n -> { for (int i = 0; i < n.length; i++) tabs.count(i, n[i]); });
        if (calendar) loadCalendar(); else load();
    }

    private void load() {
        Map<String, String> filters;
        try {
            filters = filters();
        } catch (Mistake wrong) {
            body(padded(stack(0, note(wrong.getMessage(), "bad")), 0, 29, 0, 29));
            return;
        }
        int at = offset;
        fetch("list", () -> bookings(filters, at), s -> {
            list = s;
            offset = s.offset();
            if (!calendar) draw();
        });
    }

    private void draw() {
        List<JsonObject> rows = list.rows();
        if (rows.isEmpty()) {
            String nothing = query.isEmpty() && from.getText().isBlank() && to.getText().isBlank() && status.value().isEmpty() && paid.value().isEmpty()
                    ? new String[] {"No bookings yet.", "Nobody is due to arrive.", "Nobody is staying right now.", "Nobody is due to leave today.", "No past stays yet."}[tab] : "No bookings match.";
            body(padded(clear(new BorderLayout(), framed(empty("concierge-bell", nothing), null)), 0, 29, 20, 29));
            return;
        }
        JsonObject shown = rows.stream().filter(b -> val(b, "booking_id").equals(chosen)).findFirst().orElse(rows.get(0));
        chosen = val(shown, "booking_id");
        JPanel lines = stack(0), side = stack(0, Stays.paper(this, shown));
        for (JsonObject b : rows) lines.add(row(b, b == shown, lines, side));
        body(split(framed(lines, pager(list, "bookings", o -> { offset = o; chosen = ""; load(); })), side));
    }

    private Row row(JsonObject b, boolean on, JPanel lines, JPanel side) {
        String id = val(b, "booking_id"), room = "Room " + val(b, "room_number") + ", " + readable(val(b, "room_type")).toLowerCase(Locale.ENGLISH), stay = stay(val(b, "check_in"), val(b, "check_out"));
        Row[] self = new Row[1];
        self[0] = new Row(new Fluid.Stack(4), val(b, "guest") + ", " + room + ", " + stay, on, () -> {
            chosen = id;
            for (Component c : lines.getComponents()) ((Row) c).on(c == self[0]);
            swap(side, Stays.paper(this, b));
        }) {
            @Override void background(Graphics2D p) {
                super.background(p);
                p.setColor(tone("gold-line"));
                p.draw(new Line2D.Double(14.5, 0, 14.5, getHeight()));
                p.draw(new Line2D.Double(17.5, 0, 17.5, getHeight()));
            }
        };
        self[0].setBorder(pad(11, 31, 12, 16));
        self[0].add(ends(strong(val(b, "guest")), words("#" + id, bold(14), "muted")));
        self[0].add(ends(muted(room), muted(stay)));
        self[0].add(Stays.chips(b, sample("BOOKING", id)));
        return self[0];
    }

    /* ---- Calendar ---- */

    private record Board(List<JsonObject> rooms, List<JsonObject> stays) {}

    private void loadCalendar() {
        String a = week.toString(), b = week.plusDays(days).toString();
        fetch("list", () -> {
            List<JsonObject> rooms = new ArrayList<>(), stays = new ArrayList<>();
            for (int at = 0; at < 500; at += ROWS) if (!rooms.addAll(list(desk.api.rooms(at))) || rooms.size() < at + ROWS) break;
            for (int at = 0; at < 1000; at += 100) if (!stays.addAll(rows("calendar", pairs("from", a, "to", b, "limit", "100", "offset", "" + at))) || stays.size() < at + 100) break;
            rooms.sort(RoomsView.BY_NUMBER);
            return new Board(rooms, stays);
        }, this::drawCalendar);
    }

    private void drawCalendar(Board board) {
        if (!calendar) return;
        JPanel bar = clear(new Fluid.Cols(12, 0, 0, 0, 1, 0).middle(),
                named(small("", "chevron-left", () -> { week = week.minusDays(days); loadCalendar(); }), "Earlier"),
                small("Today", null, () -> { week = today(); loadCalendar(); }),
                named(small("", "chevron-right", () -> { week = week.plusDays(days); loadCalendar(); }), "Later"),
                strong(stay(week.toString(), week.plusDays(days - 1).toString())),
                new Toggle(days == 7 ? 0 : 1, i -> { days = i == 0 ? 7 : 14; loadCalendar(); }, "1 week", "2 weeks"));
        CalendarGrid grid = new CalendarGrid(board);
        JScrollPane pane = scroll(grid);
        pane.setColumnHeaderView(grid.header());
        pane.getColumnHeader().setOpaque(false);
        Card frame = padded(new Card(new BorderLayout(), "surface", "border", 9), 1, 1, 6, 1);
        frame.add(pane);
        JPanel all = padded(clear(new BorderLayout(0, 12)), 0, 29, 20, 29);
        all.add(bar, BorderLayout.NORTH);
        all.add(frame, BorderLayout.CENTER);
        body(all);
    }

    /** Rooms down the side, days across, one bar for each stay. */
    private final class CalendarGrid extends JPanel implements Scrollable {
        private static final int ROW = 44, SIDE = 116;
        private final Board board;
        private final Map<String, Integer> lines = new HashMap<>();
        private final Map<Rectangle, JsonObject> bars = new LinkedHashMap<>();

        CalendarGrid(Board board) {
            super(null);
            this.board = board;
            setOpaque(false);
            for (JsonObject r : board.rooms()) lines.put(val(r, "roomNumber"), lines.size());
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    JsonObject b = at(e.getPoint());
                    if (b == null) return;
                    calendar = false;
                    views.choose(0);
                    tools.setVisible(true);
                    BookingsView.this.show("booking:" + val(b, "booking_id"));
                    tab(0);
                }
                @Override public void mouseMoved(MouseEvent e) {
                    JsonObject b = at(e.getPoint());
                    setCursor(Cursor.getPredefinedCursor(b == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
                    // A leading space keeps a name that looks like a web page from being drawn as one.
                    setToolTipText(b == null ? null : " " + val(b, "guest") + ", " + stay(val(b, "check_in"), val(b, "check_out")));
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        private JsonObject at(Point p) {
            for (var bar : bars.entrySet()) if (bar.getKey().contains(p)) return bar.getValue();
            return null;
        }

        private double column() { return (getWidth() - SIDE) / (double) days; }

        JComponent header() {
            JComponent h = new JComponent() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D p = pen(g);
                    p.setColor(tone("band"));
                    p.fillRect(0, 0, getWidth(), getHeight());
                    double w = (CalendarGrid.this.getWidth() - SIDE) / (double) days;
                    p.setColor(tone("text"));
                    write(p, "Room", bold(14), 34, getHeight() / 2.0);
                    for (int i = 0; i < days; i++) {
                        LocalDate d = week.plusDays(i);
                        double x = SIDE + w * i;
                        if (d.equals(today())) { p.setColor(tone("info-tint")); p.fill(new Rectangle2D.Double(x, 0, w, getHeight())); }
                        p.setColor(tone(d.equals(today()) ? "info-ink" : "muted"));
                        write(p, d.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)), sans(13), x + w / 2, 15);
                        p.setColor(tone("text"));
                        write(p, d.format(DateTimeFormatter.ofPattern(w > 62 || d.getDayOfMonth() == 1 ? "d MMM" : "d", Locale.ENGLISH)), bold(14.5), x + w / 2, 34);
                    }
                    p.setColor(tone("gold-line"));
                    p.fillRect(0, getHeight() - 1, getWidth(), 1);
                    p.dispose();
                }
            };
            h.setPreferredSize(new Dimension(100, 50));
            return h;
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            double w = column();
            bars.clear();
            for (int i = 0; i < days; i++) {
                double x = SIDE + w * i;
                if (week.plusDays(i).equals(today())) { p.setColor(tone("info-tint")); p.fill(new Rectangle2D.Double(x, 0, w, lines.size() * ROW)); }
                p.setColor(tone("border"));
                p.draw(new Line2D.Double(x, 0, x, lines.size() * ROW));
            }
            for (JsonObject r : board.rooms()) {
                int y = lines.get(val(r, "roomNumber")) * ROW;
                p.setColor(tone("text"));
                p.setFont(bold(15));
                p.drawString(val(r, "roomNumber"), 14, y + 20);
                p.setColor(tone("muted"));
                p.setFont(sans(12.5));
                String type = readable(val(r, "roomType"));
                p.drawString(type.length() > 16 ? type.substring(0, 15) + "…" : type, 14, y + 36);
                p.setColor(tone("border"));
                p.fillRect(0, y + ROW - 1, getWidth(), 1);
            }
            for (JsonObject b : board.stays()) {
                Integer line = lines.get(val(b, "room_number"));
                if (line == null) continue;
                LocalDate in = day(b, "check_in"), out = val(b, "room_held_until").isEmpty() ? day(b, "check_out") : day(b, "room_held_until");
                if (!out.isAfter(in)) out = in.plusDays(1);
                double a = Math.max(-.5, in.toEpochDay() - week.toEpochDay()), z = Math.min(days + .5, out.toEpochDay() - week.toEpochDay());
                // A stay runs from the middle of its first day to the middle of its last.
                double x1 = SIDE + Math.max(0, (a + .5) * w), x2 = SIDE + Math.min(days, z + .5) * w;
                String tone = switch (Stays.status(b)) { case "CHECKED_IN" -> "info"; case "CHECKED_OUT" -> "plain"; default -> "good"; };
                RoundRectangle2D bar = new RoundRectangle2D.Double(x1 + 2, line * ROW + 7, Math.max(6, x2 - x1 - 4), ROW - 15, 12, 12);
                p.setColor(tone(tone + "-tint"));
                p.fill(bar);
                p.setColor(tone(tone));
                p.draw(bar);
                Shape old = p.getClip();
                p.clip(bar);
                p.setColor(tone(tone + "-ink"));
                p.setFont(bold(13.5));
                p.drawString(val(b, "guest"), (float) (x1 + 11), line * ROW + 27f);
                p.setClip(old);
                bars.put(bar.getBounds(), b);
            }
            p.dispose();
        }

        @Override public Dimension getPreferredSize() { return new Dimension(500, lines.size() * ROW); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return ROW; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - ROW; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
}
