package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.JsonObject;
import java.awt.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** What came in, what is owed, and the end-of-day count. */
final class ReportsView extends Page {
    private final Tabs tabs = new Tabs(0, this::tab, "Money", "Daily closing");
    private final DateBox from = new DateBox(today().withDayOfMonth(1), false), to = new DateBox(today(), false);
    private final Toggle presets = new Toggle(0, this::preset, "This month", "Last 7 days", "Last 30 days");
    private final JPanel tools = flow(10, presets, filter("From", from), filter("Until", to));
    private List<JsonObject> rows = List.of();
    private int tab, offset;
    private boolean table, moving;

    ReportsView(ConnectedWorkspace desk) {
        super(desk);
        from.onChange(this::dates);
        to.onChange(this::dates);
        head.add(title("Reports", 33));
        head.add(tabLine(tabs, csvLink("report", () -> rows), refreshLink()));
        head.add(messages());
        head.add(tools);
        body(open(waiting(6)));
    }

    private void tab(int i) {
        tab = i;
        tabs.choose(i);
        tools.setVisible(i == 0);
        rows = List.of();
        say("");
        body(open(waiting(6)));
        refresh();
    }

    private void preset(int i) {
        moving = true;
        from.set(i == 0 ? today().withDayOfMonth(1) : today().minusDays(i == 1 ? 6 : 29));
        to.set(today());
        moving = false;
        refresh();
    }

    private void dates() {
        if (moving) return;
        presets.choose(-1);
        refresh();
    }

    @Override void refresh() {
        if (tab == 1) {
            int at = offset;
            fetch("closing", () -> rows("closing", pairs("limit", "" + ROWS, "offset", "" + at)), r -> { if (tab == 1) { rows = r; drawClosing(); } });
            return;
        }
        LocalDate a, b;
        try {
            a = from.date();
            b = to.date();
            if (b.isBefore(a)) throw new Mistake("The last day must not be before the first.");
            if (b.minusDays(366).isAfter(a)) throw new Mistake("Choose at most one year.");
        } catch (Mistake wrong) {
            rows = List.of();
            body(open(note(wrong.getMessage(), "bad")));
            return;
        }
        fetch("money", () -> rows("analytics", pairs("from", a.toString(), "to", b.toString())), r -> { if (tab == 0) { rows = r; drawMoney(); } });
    }

    private List<JsonObject> having(String key) { return rows.stream().filter(r -> r.has(key)).toList(); }

    private static JPanel methods(List<JsonObject> paid) {
        JPanel p = stack(12);
        double most = paid.stream().mapToDouble(r -> number(r, "collected").doubleValue()).max().orElse(1);
        paid.stream().sorted(Comparator.comparing((JsonObject r) -> number(r, "collected")).reversed()).forEach(r -> {
            String name = method(val(r, "payment_method")), sum = rupees(val(r, "collected"));
            p.add(stack(6, ends(text(name), strong(sum)), bar(number(r, "collected").doubleValue() / most, "chart-in", name + " " + sum)));
        });
        return p;
    }

    private void drawMoney() {
        JsonObject sum = rows.get(0);
        List<JsonObject> days = having("day"), paid = having("payment_method");
        boolean quiet = days.stream().allMatch(d -> number(d, "invoice_total").signum() == 0 && number(d, "collections").signum() == 0);
        String unit = days.size() <= 31 ? "day" : days.size() <= 126 ? "week" : "month";
        Toggle views = new Toggle(table ? 1 : 0, i -> { table = i == 1; drawMoney(); }, "Chart", "Table");
        JPanel money = card(14, clear(new Fluid.Cols(14, 1, 0, 0).middle(), DashboardView.strongTitle(table ? "Each day" : "Money by " + unit), flow(14, with(text("Invoiced"), dot("chart-out")), with(text("Received"), dot("chart-in"))), views));
        if (quiet) money.add(padded(muted("Nothing was invoiced or received in this period."), 30, 0, 60, 0));
        else if (table) {
            money.add(clear(new Fluid.Cols(14, 1.4, 1, 1), strong("Day"), right(strong("Invoiced")), right(strong("Received"))));
            for (int i = days.size() - 1; i >= 0; i--) {
                JsonObject d = days.get(i);
                money.add(rule("border"));
                money.add(clear(new Fluid.Cols(14, 1.4, 1, 1), text(weekday(day(d, "day")) + ", " + displayDate(val(d, "day"))), right(text(rupees(val(d, "invoice_total")))), right(text(rupees(val(d, "collections"))))));
            }
        } else money.add(chart(days, unit));
        JPanel statement = new Paper(false, 13, title("Statement", 25), facts(13, "Invoiced", rupees(val(sum, "invoice_total")), "Received", rupees(val(sum, "collections")), "Refunded", rupees(val(sum, "refunds"))), rule("gold-line"),
                ends(strong("Kept after refunds"), words(rupees(val(sum, "net_collections")), bold(20), "text")), rule("gold-line"), padded(DashboardView.strongTitle("How guests paid"), 8, 0, 0, 0), paid.isEmpty() ? muted("No payments in this period.") : methods(paid));
        String average = val(sum, "room_rate_per_stay_night"), open = val(sum, "open_folio_balance");
        JPanel strip = padded(clear(new Fluid.Cells(0, 170, 5)), 14, 20, 14, 10);
        String[][] figures = {{"Nights stayed", val(sum, "recorded_stay_nights"), "In this period"}, {"Average per night", average.isEmpty() ? "–" : rupees(average), "Room price, before tax"}, {"Open bills", val(sum, "open_folios"), "Now"},
            {"Still to be paid", open.isEmpty() ? "–" : rupees(open), open.isEmpty() ? "Too many open bills to add up" : "On open bills, now"}, {"Rooms occupied", val(sum, "current_occupied_rooms") + " of " + val(sum, "current_rooms"), "Now"}};
        for (String[] f : figures) strip.add(stack(0, strong(f[0]), words(f[1], bold(22), "text"), muted(f[2])));
        body(open(clear(new Fluid.Cols(18, 2.2, 1).under(820).stretched(), money, statement), banded("Rooms and open bills", strip)));
    }

    private static JComponent chart(List<JsonObject> days, String unit) {
        List<String> names = new ArrayList<>();
        List<double[]> sums = new ArrayList<>();
        String last = "";
        for (int i = 0; i < days.size(); i++) {
            LocalDate d = day(days.get(i), "day");
            String group = unit.equals("day") ? d.toString() : unit.equals("week") ? "" + i / 7 : d.toString().substring(0, 7);
            if (!group.equals(last)) {
                last = group;
                names.add(d.format(DateTimeFormatter.ofPattern(unit.equals("month") ? "MMM uu" : "d MMM", Locale.ENGLISH)));
                sums.add(new double[2]);
            }
            double[] sum = sums.get(sums.size() - 1);
            sum[0] += number(days.get(i), "invoice_total").doubleValue();
            sum[1] += number(days.get(i), "collections").doubleValue();
        }
        double[][] values = {sums.stream().mapToDouble(s -> s[0]).toArray(), sums.stream().mapToDouble(s -> s[1]).toArray()};
        return new DashboardView.Bars(names.toArray(String[]::new), values, new String[] {"invoiced", "received"}, new String[] {"chart-out", "chart-in"}, true, 330);
    }

    /* ---- Closing the day ---- */

    private void drawClosing() {
        JsonObject day = rows.get(0);
        LocalDate date = day(day, "from");
        List<JsonObject> closed = having("business_date"), paid = having("payment_method");
        boolean shut = date.isAfter(today());
        BigDecimal expected = number(day, "net_collections");
        JPanel form = new Paper(false, 13, clear(new Fluid.Cols(14, 0, 1).middle(), new JLabel(Icons.of(shut ? "lock" : "calendar-check", 27, "gold-ink")), stack(0, title(shut ? "Today is closed" : "Close " + weekday(date), 25), muted(shut ? "New payments count towards " + displayDate(date.toString()) : displayDate(date.toString())))),
                rule("gold-line"), facts(13, "Received", rupees(val(day, "collections")), "Refunded", rupees(val(day, "refunds"))), rule("gold-line"), ends(strong("Money that should be there"), words(rupees(expected), bold(20), "text")), rule("gold-line"), fact("Invoiced", rupees(val(day, "invoice_total"))),
                paid.isEmpty() ? null : methods(paid));
        if (!shut) {
            JTextField counted = input("", 14), notes = input("", 240);
            notes.putClientProperty("JTextField.placeholderText", "Who counted, or anything unusual");
            JPanel answer = stack(0);
            onChange(counted, () -> {
                try {
                    if (counted.getText().isBlank()) { swap(answer); return; }
                    BigDecimal gap = money(counted).subtract(expected);
                    swap(answer, gap.signum() == 0 ? with(words("It matches", bold(BODY), "good-ink"), Icons.of("circle-check", 19, "good-ink")) : note(ConnectedValues.money(gap.abs().toPlainString()) + (gap.signum() > 0 ? " more" : " less") + " than recorded. Check the payments before closing.", "bad"));
                } catch (Mistake wrong) {
                    swap(answer, note(wrong.getMessage(), "bad"));
                }
                form.revalidate();
            });
            form.add(field("Money you counted (₹)", counted));
            form.add(answer);
            form.add(field("Note", notes));
            form.add(main("Close the day", "lock", () -> {
                try {
                    BigDecimal n = money(counted);
                    if (n.compareTo(expected) != 0) throw new Mistake("The counted money must match before the day can be closed.");
                    String why = needed(notes, "Write a short note.");
                    say("");
                    Sheet.ask(desk, "Close " + displayDate(date.toString()) + "?", rupees(n) + " is locked in. Nobody can add or change that day's payments afterwards. New payments count towards the next day.", "Close the day", true, operation("close-day", pairs("counted", n.toPlainString(), "notes", why)), d -> saved(displayDate(date.toString()) + " is closed.", ""));
                } catch (Mistake wrong) {
                    swap(answer, note(wrong.getMessage(), "bad"));
                    form.revalidate();
                }
            }));
        }
        JPanel done = stack(12, title("Closed days", 23));
        if (closed.isEmpty()) done.add(card(0, empty("lock", offset > 0 ? "No earlier closed days." : "No day has been closed yet.")));
        for (JsonObject c : closed) {
            LocalDate d = day(c, "business_date");
            JPanel stamp = stack(-3, centre(words("" + d.getDayOfMonth(), serif(28), "text")), centre(muted(d.format(DateTimeFormatter.ofPattern("MMM uuuu", Locale.ENGLISH)))));
            done.add(card(0, clear(new Fluid.Cols(22, 84, 1), stamp, stack(10, clear(new Fluid.Cells(12, 110, 4), small("Received", val(c, "collected")), small("Refunded", val(c, "refunded")), small("Counted", val(c, "counted")), small("Invoiced", val(c, "invoice_total"))), para(val(c, "notes"), sans(BODY), "text"), muted("Closed " + displayTimestamp(val(c, "closed_at")) + " by staff no. " + val(c, "actor_id"))))));
        }
        if (offset > 0 || closed.size() == ROWS) done.add(flow(8, enabled(ConnectedUi.small("Newer", "chevron-left", () -> { offset -= ROWS; refresh(); }), offset > 0), enabled(ConnectedUi.small("Older", "chevron-right", () -> { offset += ROWS; refresh(); }), closed.size() == ROWS)));
        body(open(clear(new Fluid.Cols(24, 1, 1.6).under(820), form, done)));
    }

    private static BigDecimal money(JTextField f) { return amount(f, "-9999999999.99", "9999999999.99", "Enter the amount as a number."); }

    private static Component small(String name, String sum) { return stack(0, muted(name), strong(rupees(sum))); }
}
