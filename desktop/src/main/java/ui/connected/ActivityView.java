package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.JsonObject;
import java.awt.BorderLayout;
import java.awt.Component;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Who changed what, a day at a time. */
final class ActivityView extends Page {
    private static final Map<String, String> NAMES = Map.of("FOLIO_OPENED", "Bill started", "CHECK_IN", "Checked in", "LATE_CHECK_IN", "Checked in late", "CHECK_OUT", "Checked out", "EARLY_CHECK_OUT", "Checked out early", "EARLY_INVOICE_ISSUED", "Invoice issued for an early departure", "FINANCIAL_DAY_CLOSED", "Day closed", "PRICING_RULE_SAVED", "Season rule saved", "SERVICE_CHARGED", "Service added to the bill");
    /** What each kind of record is called, its icon, and the page where it can be seen. */
    private static final Map<String, String[]> KINDS = Map.of("BOOKING", new String[] {"Booking", "concierge-bell", "Front desk"}, "ROOM", new String[] {"Room record", "bed-double", ""}, "TASK", new String[] {"Task", "list", ""}, "INVENTORY", new String[] {"Item", "package", ""}, "SERVICE", new String[] {"Service", "receipt", "Billing"}, "RULE", new String[] {"Season rule", "tags", "Room prices"}, "CLOSING", new String[] {"Daily closing", "receipt", "Reports"}, "SETTINGS", new String[] {"Hotel details", "building", "Hotel details"}, "STAFF", new String[] {"Staff", "user-cog", "Staff accounts"});

    private final JPanel tools = flow(10);
    private List<JsonObject> rows = List.of();
    private String query = "", action = "";
    private int offset;

    ActivityView(ConnectedWorkspace desk) {
        super(desk);
        head.add(ends(title("Activity log", 33), flow(12, csvLink("activity", () -> rows), refreshLink())));
        head.add(rule("gold-line"));
        head.add(messages());
        tools.add(search("Person, action or number", "", 300, q -> { query = q.toLowerCase(Locale.ENGLISH); draw(); }));
        head.add(tools);
        body(padded(stack(0, waiting(7)), 0, 29, 0, 29));
    }

    static String words(String action) { return NAMES.getOrDefault(action, readable(action)); }

    @Override void refresh() {
        int at = offset;
        fetch("audit", () -> rows("audit", pairs("limit", "" + ROWS, "offset", "" + at)), r -> {
            rows = r;
            TreeSet<String> known = new TreeSet<>();
            for (JsonObject a : r) known.add(val(a, "action"));
            if (!known.contains(action)) action = "";
            List<String> options = new ArrayList<>(List.of("", "Any"));
            for (String a : known) { options.add(a); options.add(words(a)); }
            if (tools.getComponentCount() > 1) tools.remove(1);
            tools.add(filter("Action", new Pick(action, options.toArray(String[]::new)).onPick(a -> { action = a; draw(); })));
            tools.revalidate();
            draw();
        });
    }

    private void draw() {
        Map<LocalDate, List<JsonObject>> days = new LinkedHashMap<>();
        for (JsonObject a : rows) {
            String all = (words(val(a, "action")) + " " + val(a, "actor") + " " + readable(val(a, "target_kind")) + " " + val(a, "target_id") + " #" + val(a, "audit_id")).toLowerCase(Locale.ENGLISH);
            if (all.contains(query) && (action.isEmpty() || val(a, "action").equals(action))) days.computeIfAbsent(moment(val(a, "occurred_at")).toLocalDate(), k -> new ArrayList<>()).add(a);
        }
        JPanel turn = offset > 0 || rows.size() == ROWS ? flow(10, enabled(small("Newer", "chevron-left", () -> { offset -= ROWS; refresh(); }), offset > 0), muted("Page " + (offset / ROWS + 1)), enabled(small("Older", "chevron-right", () -> { offset += ROWS; refresh(); }), rows.size() == ROWS)) : null;
        if (days.isEmpty()) {
            body(padded(clear(new BorderLayout(), framed(empty("history", rows.isEmpty() ? "Nothing has been recorded yet." : "Nothing on this page matches."), turn == null ? null : padded(turn, 9, 14, 9, 14))), 0, 29, 20, 29));
            return;
        }
        JPanel all = stack(20);
        days.forEach((day, list) -> {
            JPanel lines = stack(0);
            for (JsonObject a : list) {
                if (lines.getComponentCount() > 0) lines.add(rule("border"));
                lines.add(line(a));
            }
            Card box = padded(new Card(new Fluid.Stack(0), "surface", "border", 9), 4, 1, 4, 1);
            box.add(lines);
            all.add(clear(new Fluid.Cols(24, 140, 1).under(620), padded(stack(0, title(day.equals(today()) ? "Today" : weekday(day), 21), muted(displayDate(day.toString()))), 10, 0, 0, 0), box));
        });
        body(open(all, turn));
    }

    private JPanel line(JsonObject a) {
        String kind = val(a, "target_kind"), id = val(a, "target_id"), what = val(a, "action");
        String[] known = KINDS.getOrDefault(kind, new String[] {readable(kind), "history", ""});
        String text = kind.equals("CLOSING") || kind.equals("SETTINGS") ? known[0] : known[0] + " " + id;
        boolean money = what.matches(".*(FOLIO|INVOICE|PAYMENT|REFUND|DISCOUNT|CHARGED).*");
        Component target = known[2].isEmpty() ? muted(text) : link(text, null, () -> desk.open(known[2], kind.equals("BOOKING") ? "booking:" + id : null));
        return padded(clear(new Fluid.Cols(16, 74, 0, 1, 0).middle(), muted(clock(moment(val(a, "occurred_at")))), new JLabel(Icons.of(money ? "receipt" : known[1], 18, "gold-ink")),
                stack(0, strong(words(what)), flow(5, target, muted("by " + Stays.or(val(a, "actor"), "a removed account")))), muted("#" + val(a, "audit_id"))), 9, 18, 9, 18);
    }
}
