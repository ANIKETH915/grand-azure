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

/** Today at the hotel: who comes and goes, which rooms are ready, the week ahead and, for administrators, today's money. */
final class DashboardView extends Page {
    /** Enough for any one day at the desk; the full lists live on the Front desk, page by page. */
    private static final int LISTED = 6, WEEK_LIMIT = 500;

    private record Now(List<JsonObject> rooms, Slice arriving, Slice leaving, List<JsonObject> staying, int stayingTotal, List<JsonObject> week, boolean weekWhole, JsonObject money, List<String[]> todo) {}

    /** What a new hotel still needs before its first guest: what to do, why, and the page to do it on. */
    private List<String[]> todo(boolean noRooms) throws Exception {
        if (!desk.admin() || desk.isDemo() || desk.setUp) return List.of();
        List<String[]> left = new ArrayList<>();
        if (rows("settings", Map.of()).stream().noneMatch(s -> val(s, "setting_key").equals("room_tax_pct") && !val(s, "setting_value").isEmpty()))
            left.add(new String[] {"Check hotel details and set the room tax", "Bills can't be opened without it.", "Hotel details"});
        if (noRooms) left.add(new String[] {"Add your rooms", "Give each one a number, type, floor and nightly price.", "Rooms"});
        if (desk.api.staff(0).size() < 2) left.add(new String[] {"Create staff accounts", "They sign in with your hotel ID, " + desk.identity.hotelId() + ".", "Staff accounts"});
        desk.setUp = left.isEmpty();
        return left;
    }

    DashboardView(ConnectedWorkspace desk) {
        super(desk);
        int hour = java.time.ZonedDateTime.now(HOTEL_ZONE).getHour();
        head.add(stack(0, flow(9, muted(weekday(today()) + ", " + today().format(DISPLAY_DATE)), words("•", bold(15), "gold-ink"), muted("Good " + (hour < 12 ? "morning" : hour < 17 ? "afternoon" : "evening") + ", " + desk.identity.fullName())), title("Today's Operations", 34)));
        head.add(messages());
        body(open(waiting(6)));
    }

    @Override void refresh() {
        fetch("today", () -> {
            LocalDate today = today();
            List<JsonObject> rooms = new ArrayList<>();
            for (int at = 0; at < 500; at += ROWS) if (!rooms.addAll(list(desk.api.rooms(at))) || rooms.size() < at + ROWS) break;
            rooms.sort(RoomsView.BY_NUMBER);
            Slice arriving = bookings(BookingsView.scope(1, today), 0), leaving = bookings(BookingsView.scope(3, today), 0);
            List<JsonObject> staying = all(BookingsView.scope(2, today));
            int stayingTotal = (int) whole(rows("folios-count", BookingsView.scope(2, today)).get(0), "total");
            // A server without the leave-by filter answers with everyone staying.
            List<JsonObject> due = leaving.rows().stream().filter(b -> !day(b, "check_out").isAfter(today)).toList();
            if (due.size() < leaving.rows().size()) {
                due = staying.stream().filter(b -> !day(b, "check_out").isAfter(today)).toList();
                leaving = new Slice(due, due.size(), 0);
            }
            List<JsonObject> week = all(pairs("status", "CONFIRMED", "from", today.toString(), "to", today.plusDays(6).toString()));
            JsonObject money = desk.admin() ? rows("closing", pairs("limit", "1")).get(0) : null;
            return new Now(rooms, arriving, leaving, staying, stayingTotal, week, week.size() < WEEK_LIMIT && staying.size() == stayingTotal, money, todo(rooms.isEmpty()));
        }, this::draw);
    }

    private List<JsonObject> all(Map<String, String> filters) throws Exception {
        List<JsonObject> out = new ArrayList<>();
        for (int at = 0; at < WEEK_LIMIT; at += 100) {
            Map<String, String> p = new HashMap<>(filters);
            p.put("limit", "100");
            p.put("offset", "" + at);
            List<JsonObject> some = rows("folios", p);
            out.addAll(some);
            if (some.size() < 100) break;
        }
        return out;
    }

    private void draw(Now n) {
        long free = n.rooms().stream().filter(r -> val(r, "status").equals("AVAILABLE")).count(), taken = n.rooms().stream().filter(r -> val(r, "status").equals("OCCUPIED")).count();
        long people = n.staying().stream().mapToLong(b -> whole(b, "guest_count")).sum();
        int share = n.rooms().isEmpty() ? 0 : Math.round(100f * taken / n.rooms().size());
        JPanel strip = padded(clear(new Fluid.Cells(0, 150, 5)), 14, 0, 14, 0);
        strip.add(figure("Arriving", String.valueOf(n.arriving().total()), "Expected today", "good", "luggage", () -> desk.open("Front desk", "tab:1")));
        strip.add(figure("Leaving", String.valueOf(n.leaving().total()), "Due out today", "warn", "log-out", () -> desk.open("Front desk", "tab:3")));
        strip.add(figure("Staying now", String.valueOf(n.stayingTotal()), n.staying().size() == n.stayingTotal() ? many(people, "guest") + " in the hotel" : "bookings", "info", "key-round", () -> desk.open("Front desk", "tab:2")));
        strip.add(figure("Rooms free", String.valueOf(free), "of " + many(n.rooms().size(), "room"), "good", "bed-double", () -> desk.open("Rooms", null)));
        strip.add(figure("Occupancy", share + "%", taken + " of " + n.rooms().size() + " occupied", "info", null, () -> desk.open("Rooms", null), ring(share)));

        JComponent money = null;
        if (n.money() != null) {
            JPanel m = padded(clear(new Fluid.Cells(0, 180, 4)), 14, 0, 14, 0);
            boolean shut = val(n.money(), "from").compareTo(today().toString()) > 0;
            String day = shut ? "Counts to " + displayDate(val(n.money(), "from")) : "Today";
            m.add(figure("Received", rupees(val(n.money(), "collections")), day, "good", "banknote", () -> desk.open("Reports", null)));
            m.add(figure("Refunded", rupees(val(n.money(), "refunds")), day, "warn", "undo-2", () -> desk.open("Reports", null)));
            m.add(figure("Invoiced", rupees(val(n.money(), "invoice_total")), day, "info", "file-check-2", () -> desk.open("Reports", null)));
            String open = val(n.money(), "open_folio_balance");
            m.add(figure("Still to be paid", open.isEmpty() ? "–" : rupees(open), "On " + many(whole(n.money(), "open_folios"), "open bill"), "bad", "receipt", () -> desk.open("Billing", null)));
            money = banded("Money today", m);
        }

        JPanel left = stack(18, movement(n), forecast(n));
        JPanel setup = null;
        if (!n.todo().isEmpty()) {
            JPanel lines = padded(stack(12), 14, 20, 16, 20);
            for (String[] t : n.todo()) lines.add(clear(new Fluid.Cols(14, 1, 0).middle(), stack(0, strong(t[0]), para(t[1])), outline("Open", "arrow-right", () -> desk.open(t[2], null))));
            setup = banded("Set up your hotel", lines);
        }
        body(open(setup, banded("Operational summary", strip), money, clear(new Fluid.Cols(18, 1.72, 1).under(980), left, map(n))));
    }

    private static JComponent figure(String name, String value, String note, String tone, String icon, Runnable go, JComponent... picture) {
        Row r = new Row(new Fluid.Cols(8, 1, 0).middle().lastFrom(185), name + ", " + value + ", " + note, false, go) {
            @Override void background(Graphics2D p) {
                if (hot()) { p.setColor(tone("subtle")); p.fillRect(2, -6, getWidth() - 4, getHeight() + 12); }
                if (getX() < 4) return;
                p.setColor(tone("gold-line"));
                p.draw(new Line2D.Double(.5, 0, .5, getHeight()));
            }
        };
        r.setBorder(pad(2, 20, 2, 18));
        r.add(stack(-1, words(name, bold(15.5), "text"), words(value, bold(value.length() > 9 ? 24 : 28), tone + "-ink"), muted(note)));
        if (picture.length > 0) r.add(picture[0]);
        else {
            JComponent badge = new JComponent() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D p = pen(g);
                    p.setColor(tone(tone + "-tint"));
                    p.fill(new RoundRectangle2D.Double(0, 0, 36, 36, 14, 14));
                    Icons.draw(p, icon, 9, 9, 18, tone(tone + "-ink"));
                    p.dispose();
                }
            };
            badge.setPreferredSize(new Dimension(36, 36));
            r.add(badge);
        }
        return r;
    }

    private static JComponent ring(int share) {
        JComponent c = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                p.setStroke(new BasicStroke(10, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                p.setColor(tone("band"));
                p.draw(new Ellipse2D.Double(6, 6, 58, 58));
                p.setColor(tone("info"));
                p.draw(new Arc2D.Double(6, 6, 58, 58, 90, -3.6 * share, Arc2D.OPEN));
                p.setColor(tone("text"));
                write(p, share + "%", bold(14), 35, 35);
                p.dispose();
            }
        };
        c.setPreferredSize(new Dimension(70, 70));
        return c;
    }

    /* ---- Guest movement ---- */

    private JComponent movement(Now n) {
        JPanel c = card(14, stack(0, words("Arrivals and departures", sans(14), "gold-ink"), strongTitle("Guest movement")));
        c.add(group("Arrivals", "good", n.arriving(), "check-in", "Nobody else is due to arrive today."));
        c.add(group("Departures", "warn", n.leaving(), "check-out", "Nobody else is due to leave today."));
        return c;
    }

    static Words strongTitle(String s) { return words(s, bold(18), "text"); }

    private JComponent group(String name, String tone, Slice s, String action, String nobody) {
        Card box = padded(new Card(new Fluid.Stack(0), "subtle", "border", 8), 11, 15, 8, 15);
        box.add(flow(5, words(name, bold(15), tone + "-ink"), muted(action.equals("check-in") ? "due today" : "due out today")));
        if (s.rows().isEmpty()) box.add(padded(muted(nobody), 4, 0, 6, 0));
        LocalDate today = today();
        // Guests who can be checked in now come before those whose stay has already ended.
        List<JsonObject> rows = new ArrayList<>(s.rows());
        rows.sort(Comparator.comparing((JsonObject b) -> action.equals("check-in") && !Stays.canArrive(b, today)).thenComparing(b -> val(b, action.equals("check-in") ? "check_in" : "check_out")));
        for (int i = 0; i < Math.min(LISTED, rows.size()); i++) {
            JsonObject b = rows.get(i);
            boolean ready = action.equals("check-in") ? Stays.canArrive(b, today) : Stays.canLeave(b, today) && (!val(b, "billing_required").equals("true") || !val(b, "invoice_id").isEmpty());
            Btn act = ready ? main(action.equals("check-in") ? "Check in" : "Check out", action.equals("check-in") ? "check" : "log-out", () -> Stays.act(this, b, action))
                    : action.equals("check-in") ? outline("Open", "file-text", () -> desk.open("Front desk", "booking:" + val(b, "booking_id"))) : outline("Open bill", "receipt", () -> desk.open("Billing", "bill:" + val(b, "booking_id")));
            JPanel line = padded(clear(new Fluid.Cols(12, 1.25, 1.2, .8, 132, 126).middle()), 8, 0, 8, 0);
            line.add(strong(val(b, "guest")));
            line.add(stack(-1, strong("Room " + val(b, "room_number")), muted(readable(val(b, "room_type")))));
            line.add(stack(-1, strong(many(whole(b, "guest_count"), "guest")), muted(nights(val(b, "check_in"), val(b, "check_out")))));
            line.add(clear(new Fluid.Flow(0), Stays.chip(b)));
            line.add(act);
            if (i > 0) box.add(rule("gold-line"));
            box.add(line);
        }
        if (s.total() > LISTED) box.add(padded(clear(new Fluid.Flow(0), link("See all " + s.total() + " on the front desk", "arrow-right", () -> desk.open("Front desk", action.equals("check-in") ? "tab:1" : "tab:3"))), 6, 0, 2, 0));
        return box;
    }

    /* ---- Room map ---- */

    private JComponent map(Now n) {
        Map<Integer, List<JsonObject>> floors = new TreeMap<>(Comparator.reverseOrder());
        for (JsonObject r : n.rooms()) floors.computeIfAbsent((int) whole(r, "floor"), k -> new ArrayList<>()).add(r);
        JPanel c = card(14, ends(stack(0, words(many(n.rooms().size(), "room") + " on " + many(floors.size(), "floor"), sans(14), "gold-ink"), strongTitle("Room map")), link("Manage rooms", "arrow-right", () -> desk.open("Rooms", null))));
        if (floors.isEmpty()) { c.add(empty("bed-double", "No rooms yet.")); return c; }
        Map<String, JsonObject> inside = new HashMap<>(), due = new HashMap<>();
        for (JsonObject b : n.staying()) inside.put(val(b, "room_id"), b);
        for (JsonObject b : n.arriving().rows()) if (Stays.canArrive(b, today())) due.put(val(b, "room_id"), b);
        JPanel levels = stack(0);
        floors.forEach((floor, rooms) -> {
            JPanel doors = clear(new Fluid.Flow(7));
            for (JsonObject r : rooms) doors.add(new Door(r, inside.get(val(r, "roomId")), due.get(val(r, "roomId"))));
            long open = rooms.stream().filter(r -> val(r, "status").equals("AVAILABLE")).count();
            JPanel level = padded(clear(new Fluid.Cols(12, 86, 1).middle()), 11, 0, 11, 0);
            level.add(stack(-1, strong("Level " + floor), muted(open + " free")));
            level.add(doors);
            levels.add(rule("gold-line"));
            levels.add(level);
        });
        c.add(levels);
        c.add(flow(14, with(muted("Free"), dot("good")), with(muted("Occupied"), dot("info")), with(muted("Cleaning"), dot("warn")), with(muted("Under repair"), dot("bad"))));
        return c;
    }

    /** One room as an arched door, coloured by its state. */
    private final class Door extends JButton {
        private final String number, tone;

        Door(JsonObject room, JsonObject inside, JsonObject due) {
            number = val(room, "roomNumber");
            tone = switch (val(room, "status")) { case "AVAILABLE" -> "good"; case "OCCUPIED" -> "info"; case "CLEANING" -> "warn"; default -> "bad"; };
            String who = inside != null ? ". " + val(inside, "guest") + ", until " + displayDate(val(inside, "check_out")) : due != null ? ". Expecting " + val(due, "guest") : "";
            named(this, "Room " + number + ", " + readable(val(room, "roomType")).toLowerCase(Locale.ENGLISH) + who);
            setPreferredSize(new Dimension(46, 54));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> desk.open("Rooms", number));
        }

        private Path2D arch(double in) {
            double w = 46 - 2 * in, r = Math.min(w / 2, 20);
            Path2D p = new Path2D.Double();
            p.moveTo(in, 53 - (in > 1 ? 1 : 0));
            p.lineTo(in, in + r);
            p.append(new Arc2D.Double(in, in, w, r * 2, 180, -180, Arc2D.OPEN), true);
            p.lineTo(46 - in, 53 - (in > 1 ? 1 : 0));
            p.closePath();
            return p;
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            Shape door = arch(1);
            boolean full = tone.equals("info");
            p.setColor(tone(full ? "info" : tone.equals("good") ? "surface" : tone + "-tint"));
            p.fill(door);
            if (tone.equals("warn")) {
                Shape old = p.getClip();
                p.clip(door);
                p.setColor(fade(tone("warn"), .22));
                p.setStroke(new BasicStroke(4));
                for (int x = -54; x < 60; x += 11) p.draw(new Line2D.Double(x, 54, x + 54, 0));
                p.setClip(old);
            }
            p.setColor(tone(tone));
            p.setStroke(tone.equals("bad") ? new BasicStroke(1.3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[] {3, 3}, 0) : new BasicStroke(getModel().isRollover() ? 2.2f : 1.3f));
            p.draw(door);
            p.setStroke(new BasicStroke(.9f));
            p.setColor(full ? fade(Color.WHITE, .5) : fade(tone(tone), .5));
            p.draw(arch(4));
            p.setColor(full ? (dark() ? NAVY_DEEP : Color.WHITE) : tone(tone + "-ink"));
            write(p, number, bold(number.length() > 4 ? 11.5 : 15), 23, 36);
            if (isFocusOwner()) focus(p, 46, 54, tone("brand"));
            p.dispose();
        }
    }

    /* ---- The week ahead ---- */

    private JComponent forecast(Now n) {
        LocalDate today = today();
        int[] in = new int[7], out = new int[7];
        for (JsonObject b : n.week()) {
            int a = (int) (day(b, "check_in").toEpochDay() - today.toEpochDay());
            if (a >= 0 && a < 7) in[a]++;
        }
        List<JsonObject> leaving = new ArrayList<>(n.week());
        leaving.addAll(n.staying());
        for (JsonObject b : leaving) {
            int z = (int) (day(b, "check_out").toEpochDay() - today.toEpochDay());
            if (z >= 0 && z < 7) out[z]++;
        }
        JPanel c = card(12, ends(stack(0, words(stay(today.toString(), today.plusDays(6).toString()), sans(14), "gold-ink"), strongTitle("Seven-day forecast")), flow(14, with(text("Arrivals"), dot("chart-in")), with(text("Departures"), dot("chart-out")))));
        String[] names = new String[7];
        for (int i = 0; i < 7; i++) names[i] = i == 0 ? "Today" : today.plusDays(i).format(DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH));
        c.add(new Bars(names, new double[][] {toDouble(in), toDouble(out)}, new String[] {"arriving", "leaving"}, new String[] {"chart-in", "chart-out"}, false, 210));
        if (!n.weekWhole()) c.add(note("The hotel has more bookings this week than this chart can count. The front desk has them all.", "info"));
        return c;
    }

    private static double[] toDouble(int[] n) { return Arrays.stream(n).asDoubleStream().toArray(); }

    /** Pairs of bars on one scale, with the numbers of the group under the pointer. */
    static final class Bars extends Drawing {
        private final String[] names, series, tones;
        private final double[][] values;
        private final boolean rupees;
        private int over = -1;

        Bars(String[] names, double[][] values, String[] series, String[] tones, boolean rupees, int height) {
            this.names = names;
            this.values = values;
            this.series = series;
            this.tones = tones;
            this.rupees = rupees;
            setPreferredSize(new Dimension(300, height));
            StringBuilder spoken = new StringBuilder();
            for (int i = 0; i < names.length; i++) spoken.append(names[i]).append(": ").append(tell(i)).append(". ");
            getAccessibleContext().setAccessibleName(spoken.toString());
            MouseAdapter m = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) { point((int) Math.floor((e.getX() - left()) / group())); }
                @Override public void mouseExited(MouseEvent e) { point(-1); }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private void point(int i) {
            int next = i >= 0 && i < names.length ? i : -1;
            if (next != over) { over = next; repaint(); }
        }

        private int left() { return rupees ? 62 : 34; }
        private double group() { return (getWidth() - left() - 2) / (double) names.length; }
        private String say(double v) { return rupees ? ConnectedValues.rupees(String.valueOf(new java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP))) : String.valueOf((long) v); }
        private String tell(int i) { return say(values[0][i]) + " " + series[0] + ", " + say(values[1][i]) + " " + series[1]; }

        private static String brief(double v) {
            if (v >= 1e7) return "₹" + trim(v / 1e7) + " Cr";
            if (v >= 1e5) return "₹" + trim(v / 1e5) + " L";
            if (v >= 1e3) return "₹" + trim(v / 1e3) + "k";
            return "₹" + trim(v);
        }

        private static String trim(double v) { return new java.math.BigDecimal(v).setScale(1, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            double most = Math.max(rupees ? 100 : 4, Math.max(Arrays.stream(values[0]).max().orElse(0), Arrays.stream(values[1]).max().orElse(0)));
            double unit = Math.pow(10, Math.floor(Math.log10(most / 4))), step = unit * 10;
            for (double nice : new double[] {1, 2, 2.5, 5, 10}) if ((rupees || nice != 2.5 || unit >= 10) && unit * nice * 4 >= most) { step = unit * nice; break; }
            if (!rupees) step = Math.max(1, Math.ceil(step));
            int base = getHeight() - 26, top = 12, left = left();
            double full = step * 4, w = group(), bar = Math.min(28, Math.max(2, w * .3)), space = Math.min(2, w * .06);
            for (int i = 0; i <= 4; i++) {
                double y = base - (base - top) * i / 4.0;
                p.setColor(tone(i == 0 ? "border-strong" : "border"));
                p.draw(new Line2D.Double(left, y, getWidth(), y));
                p.setColor(tone("muted"));
                p.setFont(sans(13));
                String mark = rupees ? brief(step * i) : String.valueOf((long) (step * i));
                p.drawString(mark, left - 9 - p.getFontMetrics().stringWidth(mark), (float) y + 5);
            }
            int every = (int) Math.ceil(names.length * 58.0 / Math.max(1, getWidth() - left));
            for (int i = 0; i < names.length; i++) {
                double mid = left + w * (i + .5);
                if (i == over) { p.setColor(tone("band")); p.fill(new RoundRectangle2D.Double(left + w * i + 1, top - 8, w - 2, base - top + 8, 10, 10)); }
                for (int s = 0; s < 2; s++) {
                    double h = (base - top) * values[s][i] / full;
                    if (h <= 0) continue;
                    h = Math.max(2, h);
                    double x = s == 0 ? mid - bar - space / 2 : mid + space / 2, arc = Math.min(8, bar);
                    Area shape = new Area(new RoundRectangle2D.Double(x, base - h, bar, h + arc, arc, arc));
                    shape.intersect(new Area(new Rectangle2D.Double(x, base - h, bar, h)));
                    p.setColor(tone(tones[s]));
                    p.fill(shape);
                }
                if (i % every == 0) { p.setColor(tone("muted")); write(p, names[i], sans(13), mid, getHeight() - 10); }
            }
            if (over >= 0) {
                String text = names[over] + ": " + tell(over);
                p.setFont(bold(14));
                int tw = p.getFontMetrics().stringWidth(text) + 22;
                double x = Math.max(left, Math.min(getWidth() - tw, left + w * (over + .5) - tw / 2.0));
                p.setColor(NAVY);
                p.fill(new RoundRectangle2D.Double(x, 0, tw, 30, 10, 10));
                p.setColor(GOLD);
                p.draw(new RoundRectangle2D.Double(x + .5, .5, tw - 1, 29, 10, 10));
                p.setColor(NAV_TEXT);
                write(p, text, bold(14), x + tw / 2.0, 15);
            }
            p.dispose();
        }
    }
}
