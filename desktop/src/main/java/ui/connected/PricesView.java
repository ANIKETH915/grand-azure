package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.JsonObject;
import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Suggested room prices for a day, and the season rules behind them. */
final class PricesView extends Page {
    private final Tabs tabs = new Tabs(0, this::tab, "Price suggestions", "Season rules");
    private final DateBox date = new DateBox(today(), false);
    private final JPanel tools = stack(0);
    private final Words about = muted("");
    private List<JsonObject> rows = List.of();
    private int tab;
    private String chosen = "";

    PricesView(ConnectedWorkspace desk) {
        super(desk);
        date.onChange(this::refresh);
        head.add(title("Room prices", 33));
        head.add(tabLine(tabs, csvLink("room-prices", () -> rows), refreshLink()));
        head.add(messages());
        head.add(tools);
        tab(0);
    }

    private void tab(int i) {
        tab = i;
        tabs.choose(i);
        rows = List.of();
        say("");
        if (i == 0) swap(tools, flow(12, filter("Prices for", date), about));
        else swap(tools, ends(muted("A rule raises or lowers the suggested price of one room type between two dates."), main("Add a rule", "plus", () -> rule(null))));
        body(padded(stack(0, waiting(6)), 0, 29, 0, 29));
        if (desk.showing(this)) refresh();
    }

    @Override void refresh() {
        if (tab == 1) {
            fetch("rules", () -> rows("rules", pairs("limit", "100")), r -> { if (tab == 1) { rows = r; drawRules(); } });
            return;
        }
        LocalDate day;
        try {
            day = date.date();
            if (day.isBefore(today()) || day.isAfter(today().plusYears(2))) throw new Mistake("Choose a day from today up to two years ahead.");
        } catch (Mistake wrong) {
            rows = List.of();
            body(padded(stack(0, note(wrong.getMessage(), "bad")), 0, 29, 0, 29));
            return;
        }
        about.setText(weekday(day) + ". From how full each room type is, the weekend, and your season rules.");
        fetch("prices", () -> {
            List<JsonObject> all = new ArrayList<>();
            for (int o = 0; o < 1000; o += 100) if (!all.addAll(rows("pricing", pairs("date", day.toString(), "limit", "100", "offset", "" + o))) || all.size() < o + 100) break;
            return all;
        }, r -> { if (tab == 0) { rows = r; drawPrices(day); } });
    }

    private static String percent(BigDecimal n) { return (n.signum() > 0 ? "+" : n.signum() < 0 ? "−" : "") + n.abs().stripTrailingZeros().toPlainString() + "%"; }

    private void drawPrices(LocalDate day) {
        if (rows.isEmpty()) { body(padded(clear(new BorderLayout(), framed(empty("tags", "No rooms to price."), null)), 0, 29, 20, 29)); return; }
        JsonObject first = rows.stream().filter(r -> val(r, "room_id").equals(chosen)).findFirst().orElse(rows.get(0));
        chosen = val(first, "room_id");
        JPanel side = stack(0, price(first, day));
        Fluid.Column all = padded(new Fluid.Column(18), 0, 0, 0, 8);
        List<Tile> tiles = new ArrayList<>();
        Map<String, List<JsonObject>> types = new LinkedHashMap<>();
        for (JsonObject r : rows) types.computeIfAbsent(val(r, "room_type"), k -> new ArrayList<>()).add(r);
        types.forEach((type, rooms) -> {
            long booked = whole(rooms.get(0), "booked"), of = whole(rooms.get(0), "inventory");
            JComponent full = bar(of == 0 ? 0 : booked / (double) of, "gold", booked + " of " + of + " booked");
            JPanel cells = clear(new Fluid.Cells(8, 300, 2));
            for (JsonObject r : rooms) {
                BigDecimal change = number(r, "recommended").compareTo(number(r, "price")) == 0 ? BigDecimal.ZERO : number(r, "adjustment_pct");
                Tile[] self = new Tile[1];
                self[0] = padded(new Tile(new Fluid.Cols(12, 0, 1, 0, 1, 0).middle(), "Room " + val(r, "room_number") + ", now " + rupees(val(r, "price")) + ", suggested " + rupees(val(r, "recommended")), r == first, () -> {
                    chosen = val(r, "room_id");
                    for (Tile t : tiles) t.on(t == self[0]);
                    swap(side, price(r, day));
                }), 9, 12, 9, 13);
                self[0].add(plate(val(r, "room_number")));
                self[0].add(stack(0, muted("Now"), text(rupees(val(r, "price")))));
                self[0].add(new JLabel(Icons.of("arrow-right", 16, "gold-ink")));
                self[0].add(stack(0, muted("Suggested"), strong(rupees(val(r, "recommended")))));
                self[0].add(new Chip(percent(change), change.signum() > 0 ? "warn" : change.signum() < 0 ? "info" : "plain", ""));
                tiles.add(self[0]);
                cells.add(self[0]);
            }
            all.add(stack(8, clear(new Fluid.Cols(12, 1, 110, 0).middle(), title(readable(type), 21), full, muted(booked + " of " + of + " booked")), cells));
        });
        body(split(scroll(all), side));
    }

    private JPanel price(JsonObject r, LocalDate day) {
        String number = val(r, "room_number");
        JTextField next = input(number(r, "recommended").stripTrailingZeros().toPlainString(), 13);
        JPanel trouble = stack(0);
        return card(13, plaque("Room " + number, readable(val(r, "room_type"))), facts(11, "Price now", rupees(val(r, "price")), "How full", number(r, "occupancy_pct").setScale(0, java.math.RoundingMode.HALF_UP) + "% on " + displayDate(day.toString()), "Suggested change", percent(number(r, "adjustment_pct")), "Suggested price", rupees(val(r, "recommended"))),
                trouble, field("New price per night (₹)", next), main("Change price", "tags", () -> {
                    swap(trouble);
                    try {
                        BigDecimal rate = amount(next, "0.01", "9999999999.99", "Enter the new price per night.");
                        if (rate.compareTo(number(r, "price")) == 0) throw new Mistake("That is already the room's price.");
                        say("");
                        Sheet.ask(desk, "Change the price of room " + number + "?", "From " + rupees(val(r, "price")) + " to " + rupees(rate) + " a night, for new bookings.", "Change price", false, operation("price-apply", pairs("roomId", val(r, "room_id"), "expectedBase", val(r, "price"), "rate", rate.toPlainString())), d -> saved("Room " + number + " now costs " + rupees(rate) + " a night.", ""));
                    } catch (Mistake wrong) {
                        swap(trouble, note(wrong.getMessage(), "bad"));
                    }
                }), note("This changes the room's normal price, for every new booking. Bookings already made keep theirs.", "warn"));
    }

    /* ---- Rules ---- */

    private void drawRules() {
        String now = today().toString();
        JPanel all = stack(12);
        String[] names = {"Running now", "Coming up", "Over", "Switched off"};
        for (int g = 0; g < names.length; g++) {
            int group = g;
            List<JsonObject> mine = rows.stream().filter(r -> group(r, now) == group).toList();
            if (mine.isEmpty()) continue;
            all.add(padded(flow(8, title(names[g], 21), muted("" + mine.size())), 6, 0, 0, 0));
            JPanel cells = clear(new Fluid.Cells(12, 330, 3));
            for (JsonObject r : mine) {
                BigDecimal by = number(r, "adjustment");
                cells.add(card(11, ends(words(readable(val(r, "room_type")), bold(18), "text"), new Chip(percent(by), by.signum() > 0 ? "warn" : by.signum() < 0 ? "info" : "plain", "")), ConnectedUi.rule("gold-line"),
                        facts(9, "Dates", stay(val(r, "start_date"), val(r, "end_date")), "Never below", rupees(val(r, "min_rate")), "Never above", rupees(val(r, "max_rate"))), clear(new Fluid.Flow(0), link("Edit rule", "pencil", () -> rule(r)))));
            }
            all.add(cells);
        }
        body(rows.isEmpty() ? padded(clear(new BorderLayout(), framed(empty("tags", "No season rules yet."), null)), 0, 29, 20, 29) : open(all));
    }

    private static int group(JsonObject r, String now) { return val(r, "end_date").compareTo(now) < 0 ? 2 : !val(r, "active").equals("true") ? 3 : val(r, "start_date").compareTo(now) > 0 ? 1 : 0; }

    private void rule(JsonObject r) {
        boolean fresh = r == null;
        Pick type = new Pick(fresh ? "STANDARD" : val(r, "room_type"), Arrays.copyOfRange(RoomsView.types("", ""), 2, 12));
        DateBox from = new DateBox(fresh ? today() : day(r, "start_date"), false), to = new DateBox(fresh ? today().plusDays(7) : day(r, "end_date"), false);
        JTextField by = input(fresh ? "10" : number(r, "adjustment").stripTrailingZeros().toPlainString(), 7), min = input(fresh ? "" : val(r, "min_rate"), 13), max = input(fresh ? "" : val(r, "max_rate"), 13);
        JCheckBox on = new JCheckBox("In use", fresh || val(r, "active").equals("true"));
        Sheet s = new Sheet(desk, fresh ? "Add a season rule" : "Edit season rule", null, 470);
        s.put(field("Room type", type), clear(new Fluid.Cols(12, 1, 1), field("From", from), field("Until (last day)", to)), field("Raise or lower by (%)", by), para("Use a minus sign to lower the price, for example -10."), clear(new Fluid.Cols(12, 1, 1), field("Never suggest below (₹)", min), field("Never suggest above (₹)", max)), on);
        say("");
        s.onSave(fresh ? "Add rule" : "Save changes", false, () -> {
            LocalDate a = from.date(), b = to.date();
            if (b.isBefore(a)) throw new Mistake("The last day must not be before the first.");
            BigDecimal low = amount(min, "0.01", "9999999999.99", "Enter the lowest price."), high = amount(max, "0.01", "9999999999.99", "Enter the highest price.");
            if (low.compareTo(high) > 0) throw new Mistake("The lowest price is above the highest.");
            s.send(operation("rule-save", pairs("id", fresh ? "" : val(r, "id"), "type", type.value(), "from", a.toString(), "to", b.toString(), "min", low.toPlainString(), "max", high.toPlainString(), "adjustment", amount(by, "-50", "100", "Enter a percentage from -50 to 100.").toPlainString(), "active", "" + on.isSelected())), d -> saved(fresh ? "The rule is added." : "The rule is changed.", ""));
        });
        s.open();
    }
}
