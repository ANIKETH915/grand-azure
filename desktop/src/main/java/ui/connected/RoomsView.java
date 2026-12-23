package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import api.HotelApi;
import com.google.gson.JsonObject;
import java.awt.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Rooms by floor, the work to be done in them, and the supplies in store. */
final class RoomsView extends Page {
    static final Comparator<JsonObject> BY_NUMBER = Comparator.comparing((JsonObject r) -> val(r, "roomNumber").replaceAll("\\d+", "").toLowerCase(Locale.ENGLISH)).thenComparing(r -> digits(val(r, "roomNumber"))).thenComparing(r -> val(r, "roomNumber"));
    private static final String[] TYPES = {"STANDARD", "DELUXE", "SUITE", "LUXURY_SUITE", "PRESIDENTIAL_SUITE"}, STATES = {"", "AVAILABLE", "OCCUPIED", "CLEANING", "MAINTENANCE"};

    private final Tabs tabs = new Tabs(0, this::tab, "All rooms", "Housekeeping", "Repairs and supplies");
    private final Toggle cleaning = new Toggle(0, i -> { part = i; taskOffset = 0; picked = ""; reset(); }, "Cleaning", "Guest requests"), upkeep = new Toggle(0, i -> { part = i; taskOffset = 0; picked = ""; reset(); }, "Repairs", "Supplies", "Stock history");
    private final JPanel choices = clear(new Fluid.Cols(0, 0)), tools = stack(12);
    private final JTextField find;
    private final Pick type = new Pick("", types("", "Any"));
    private List<JsonObject> rooms = List.of(), work = List.of();
    private int tab, part, state, taskOffset;
    private String query = "", chosen = "", picked = "";
    private boolean loaded;

    RoomsView(ConnectedWorkspace desk) {
        super(desk);
        find = search("Room number", "", 260, q -> { query = q; if (loaded) draw(); });
        type.onPick(t -> { if (loaded) draw(); });
        head.add(title("Rooms", 33));
        head.add(tabLine(tabs, choices, refreshLink()));
        head.add(messages());
        head.add(tools);
        body(padded(stack(0, waiting(7)), 0, 29, 0, 29));
    }

    private static BigDecimal digits(String s) {
        String d = s.replaceAll("\\D", "");
        return d.isEmpty() ? BigDecimal.ZERO : new BigDecimal(d);
    }

    static String[] types(String value, String name) {
        List<String> all = new ArrayList<>(List.of(value, name));
        for (String t : TYPES) { all.add(t); all.add(readable(t)); }
        return all.toArray(String[]::new);
    }

    @Override void show(String what) { chosen = what; }

    private void tab(int i) {
        tab = i;
        part = 0;
        taskOffset = 0;
        picked = "";
        cleaning.choose(0);
        upkeep.choose(0);
        tabs.choose(i);
        reset();
    }

    private void reset() {
        say("");
        find.setText("");
        query = "";
        body(padded(stack(0, waiting(6)), 0, 29, 0, 29));
        refresh();
    }

    private String kind() { return tab == 1 ? part == 0 ? "HOUSEKEEPING" : "GUEST_REQUEST" : "MAINTENANCE"; }

    private record Loaded(List<JsonObject> rooms, List<JsonObject> work) {}

    @Override void refresh() {
        int at = taskOffset, t = tab, p = part;
        String kind = kind();
        fetch("rooms", () -> {
            List<JsonObject> all = new ArrayList<>();
            for (int o = 0; o < 1000; o += ROWS) if (!all.addAll(list(desk.api.rooms(o))) || all.size() < o + ROWS) break;
            all.sort(BY_NUMBER);
            Map<String, String> page = pairs("limit", "" + ROWS, "offset", "" + at);
            List<JsonObject> jobs = List.of();
            if (t == 1 || t == 2 && p == 0) { page.put("kind", kind); jobs = rows("tasks", page); }
            if (t == 2 && p > 0) jobs = rows(p == 1 ? "inventory" : "movements", page);
            return new Loaded(all, jobs);
        }, got -> {
            if (t != tab || p != part) return;
            rooms = got.rooms();
            work = got.work();
            loaded = true;
            tabs.count(0, rooms.size());
            draw();
        });
    }

    private void draw() {
        swap(choices, tab == 1 ? cleaning : tab == 2 ? upkeep : null);
        if (tab == 0) drawRooms();
        else if (tab == 1 || part == 0) drawTasks();
        else if (part == 1) drawSupplies();
        else drawMovements();
    }

    /* ---- Rooms ---- */

    private void drawRooms() {
        Object[] strip = new Object[STATES.length * 3];
        for (int i = 0; i < STATES.length; i++) {
            String s = STATES[i];
            strip[i * 3] = i == 0 ? "All rooms" : s.equals("AVAILABLE") ? "Free" : s.equals("MAINTENANCE") ? "Under repair" : readable(s);
            strip[i * 3 + 1] = new String[] {null, "good", "info", "warn", "bad"}[i];
            strip[i * 3 + 2] = rooms.stream().filter(r -> s.isEmpty() || val(r, "status").equals(s)).count();
        }
        Component add = desk.admin() ? main("Add room", "plus", () -> roomForm(null)) : new JLabel();
        if (find.getParent() == null || tools.getComponentCount() != 2 || !find.hasFocus()) swap(tools, counts(state, i -> { state = i; draw(); }, strip), ends(flow(10, find, filter("Type", type)), add));
        else { tools.remove(0); tools.add(counts(state, i -> { state = i; draw(); }, strip), 0); tools.revalidate(); }
        List<JsonObject> shown = rooms.stream().filter(r -> STATES[state].isEmpty() || val(r, "status").equals(STATES[state])).filter(r -> type.value().isEmpty() || type.value().equals(val(r, "roomType"))).filter(r -> val(r, "roomNumber").toLowerCase(Locale.ENGLISH).contains(query.toLowerCase(Locale.ENGLISH))).toList();
        if (shown.isEmpty()) {
            body(padded(clear(new BorderLayout(), framed(empty("bed-double", rooms.isEmpty() ? "No rooms yet." : "No room matches."), null)), 0, 29, 20, 29));
            return;
        }
        JsonObject first = shown.stream().filter(r -> val(r, "roomNumber").equals(chosen)).findFirst().orElseGet(() -> shown.stream().max(Comparator.comparing((JsonObject r) -> whole(r, "floor")).thenComparing(BY_NUMBER.reversed())).orElseThrow());
        chosen = val(first, "roomNumber");
        JPanel side = stack(0);
        Map<Integer, List<JsonObject>> floors = new TreeMap<>(Comparator.reverseOrder());
        for (JsonObject r : shown) floors.computeIfAbsent((int) whole(r, "floor"), k -> new ArrayList<>()).add(r);
        List<Tile> tiles = new ArrayList<>();
        Fluid.Column levels = new Fluid.Column(0);
        floors.forEach((floor, list) -> {
            JPanel cells = clear(new Fluid.Cells(10, 236, 3));
            for (JsonObject r : list) cells.add(tile(r, r == first, tiles, side));
            JPanel level = padded(clear(new Fluid.Cols(16, 48, 1)), 13, 0, 13, 8);
            level.add(stack(-3, centre(muted("Floor")), centre(words(String.valueOf(floor), bold(23), "text"))));
            level.add(cells);
            levels.add(rule("gold-line"));
            levels.add(level);
        });
        drawRoom(first, side);
        body(split(scroll(levels), side));
    }

    private Tile tile(JsonObject r, boolean on, List<Tile> tiles, JPanel side) {
        String number = val(r, "roomNumber");
        Tile[] self = new Tile[1];
        self[0] = padded(new Tile(new Fluid.Stack(7), "Room " + number + ", " + readable(val(r, "roomType")) + ", " + readable(val(r, "status")), on, () -> {
            chosen = number;
            for (Tile t : tiles) t.on(t == self[0]);
            drawRoom(r, side);
        }), 11, 13, 11, 12);
        self[0].add(ends(clear(new Fluid.Flow(0), plate(number)), Stays.room(val(r, "status"))));
        self[0].add(stack(-1, strong(readable(val(r, "roomType"))), with(muted(many(whole(r, "capacity"), "guest") + "   " + rupees(val(r, "price")) + "/night"), Icons.of("users-round", 14, "muted"))));
        tiles.add(self[0]);
        return self[0];
    }

    private void drawRoom(JsonObject r, JPanel side) {
        JPanel stay = stack(0), buttons = stack(8);
        String id = val(r, "roomId"), number = val(r, "roomNumber"), status = val(r, "status");
        boolean inside = status.equals("OCCUPIED");
        swap(side, card(12, plaque("Room " + number, readable(val(r, "roomType"))), facts(9, "Capacity", many(whole(r, "capacity"), "guest"), "Floor", val(r, "floor"), "Nightly rate", rupees(val(r, "price"))), fact("Status", atEnd(Stays.room(status))), stay, buttons));
        Component mark = sample("ROOM", id);
        if (mark != null) stay.add(fact("Record", atEnd(mark)));
        // The server matches part of a number, so 10 also finds 101.
        fetch("stay", () -> rows("folios", pairs("roomNumber", number, "status", inside ? "CHECKED_IN" : "CONFIRMED", "from", inside ? "" : today().toString(), "limit", "100")).stream().filter(b -> val(b, "room_id").equals(id)).min(Comparator.comparing(b -> val(b, "check_in"))).orElse(null), b -> {
            if (!chosen.equals(number)) return;
            if (b != null) {
                stay.add(padded(stack(9, rule("gold-line"), strong(inside ? "Staying now" : "Next booking"), facts(9, "Guest", val(b, "guest"), "Booking", "#" + val(b, "booking_id"), "Stay", stay(val(b, "check_in"), val(b, "check_out")))), 2, 0, 0, 0));
                buttons.add(main("Open booking", "concierge-bell", () -> desk.open("Front desk", "booking:" + val(b, "booking_id"))), 0);
            }
            side.revalidate();
            side.repaint();
        });
        if (status.equals("CLEANING")) buttons.add(main("Mark clean", "check", () -> {
            say("");
            Sheet.ask(desk, "Room " + number + " is clean?", "Its cleaning tasks are marked done and the room can be given to guests.", "Mark clean", false, operation("room-ready", pairs("roomId", id)), d -> saved("Room " + number + " is ready for guests.", ""));
        }));
        buttons.add(outline("Add a task", "plus", () -> taskForm(r, null)));
        if (desk.admin()) {
            JPanel more = clear(new Fluid.Flow(14, .5), link("Edit room", "pencil", () -> roomForm(r)));
            if (status.equals("MAINTENANCE")) more.add(link("Bring back", "check", () -> release(r)));
            else if (!inside) more.add(danger("Take out of use", "wrench", () -> {
                say("");
                Sheet.ask(desk, "Take room " + number + " out of use?", "Nobody can book it until you bring it back.", "Take out of use", true, operation("room-hold", pairs("roomId", id)), d -> saved("Room " + number + " is out of use.", ""));
            }));
            buttons.add(more);
        }
    }

    private void release(JsonObject r) {
        String number = val(r, "roomNumber");
        Answers next = new Answers(2, 0, "Clean it first", "Free for guests now");
        Sheet s = new Sheet(desk, "Bring room " + number + " back", null, 440);
        s.put(field("What happens next?", next));
        say("");
        s.onSave("Bring back", false, () -> {
            boolean clean = next.chosen() == 0;
            var release = operation("room-release", pairs("roomId", val(r, "roomId")));
            s.send(() -> {
                String day = release.call();
                if (!clean) desk.api.roomStatus(whole(r, "roomId"), "AVAILABLE");
                return day;
            }, d -> saved("Room " + number + (clean ? " is back and waiting for cleaning." : " is free for guests."), ""));
        });
        s.open();
    }

    private void roomForm(JsonObject r) {
        boolean fresh = r == null;
        JTextField number = input(fresh ? "" : val(r, "roomNumber"), 20), floor = input(fresh ? "1" : val(r, "floor"), 3), price = input(fresh ? "" : val(r, "price"), 13), sleeps = input(fresh ? "2" : val(r, "capacity"), 2);
        Pick kind = new Pick(fresh ? "STANDARD" : val(r, "roomType"), Arrays.copyOfRange(types("", ""), 2, 12));
        Sheet s = new Sheet(desk, fresh ? "Add a room" : "Edit room " + val(r, "roomNumber"), null, 470);
        s.put(field("Room number", number), field("Type", kind), clear(new Fluid.Cols(12, 1, 1), field("Floor", floor), field("Sleeps", sleeps)), field("Price per night (₹)", price), fresh ? null : note("A new price is for new bookings. Bookings already made keep theirs.", "info"));
        say("");
        s.onSave(fresh ? "Add room" : "Save changes", false, () -> {
            var in = new HotelApi.RoomInput(needed(number, "Enter the room number."), kind.value(), count(floor, 0, 200, "Enter a floor from 0 to 200."), amount(price, "0.01", "9999999999.99", "Enter the price per night."), count(sleeps, 1, 20, "A room sleeps between 1 and 20."));
            s.send(() -> {
                if (fresh) desk.api.createRoom(in); else desk.api.updateRoom(whole(r, "roomId"), in);
                return "";
            }, d -> { chosen = in.roomNumber(); saved("Room " + in.roomNumber() + (fresh ? " is added." : " is changed."), ""); });
        });
        s.open();
    }

    /* ---- Work ---- */

    private void drawTasks() {
        String kind = kind(), add = switch (kind) { case "HOUSEKEEPING" -> "Add cleaning task"; case "MAINTENANCE" -> "Add repair"; default -> "Add guest request"; };
        if (!find.isShowing() || !find.hasFocus()) swap(tools, ends(flow(10, find, csvLink(kind.toLowerCase(Locale.ENGLISH) + "-tasks", () -> work)), main(add, "plus", () -> taskForm(null, kind))));
        List<JsonObject> shown = work.stream().filter(t -> val(t, "room_number").toLowerCase(Locale.ENGLISH).contains(query.toLowerCase(Locale.ENGLISH))).toList();
        if (shown.isEmpty()) {
            body(padded(clear(new BorderLayout(), framed(empty(kind.equals("MAINTENANCE") ? "wrench" : "sparkles", work.isEmpty() ? "Nothing to do here." : "No task matches."), turner(work.size()))), 0, 29, 20, 29));
            return;
        }
        String[][] groups = {{"OPEN", "To start", "warn"}, {"IN_PROGRESS", "Under way", "info"}, {"COMPLETED", "Finished", "good"}};
        List<JsonObject> ordered = new ArrayList<>();
        for (String[] g : groups) shown.stream().filter(t -> val(t, "status").equals(g[0])).forEach(ordered::add);
        JsonObject first = ordered.stream().filter(t -> val(t, "id").equals(picked)).findFirst().orElse(ordered.get(0));
        picked = val(first, "id");
        JPanel side = stack(0, taskCard(first));
        Fluid.Column lists = padded(new Fluid.Column(7), 0, 0, 0, 8);
        List<Tile> tiles = new ArrayList<>();
        for (String[] g : groups) {
            List<JsonObject> mine = ordered.stream().filter(t -> val(t, "status").equals(g[0])).toList();
            if (mine.isEmpty()) continue;
            lists.add(padded(flow(8, with(strong(g[1]), dot(g[2])), muted(String.valueOf(mine.size()))), 6, 0, 0, 0));
            for (JsonObject t : mine) {
                Tile[] self = new Tile[1];
                self[0] = padded(new Tile(new Fluid.Cols(14, 0, 1, 0).middle(), "Room " + val(t, "room_number") + ", " + val(t, "description"), t == first, () -> {
                    picked = val(t, "id");
                    for (Tile x : tiles) x.on(x == self[0]);
                    swap(side, taskCard(t));
                }), 10, 13, 10, 14);
                self[0].add(plate(val(t, "room_number")));
                self[0].add(stack(-1, strong(val(t, "description")), muted(Stays.or(val(t, "assignee"), "Nobody assigned"))));
                self[0].add(g[0].equals("COMPLETED") ? muted(displayTimestamp(val(t, "completed_at"))) : val(t, "priority").equals("NORMAL") ? muted("") : new Chip(readable(val(t, "priority")), val(t, "priority").equals("URGENT") ? "bad" : "warn", null));
                tiles.add(self[0]);
                lists.add(self[0]);
            }
        }
        JComponent turn = turner(work.size());
        if (turn != null) lists.add(turn);
        body(split(scroll(lists), side));
    }

    private JComponent turner(int count) {
        if (taskOffset == 0 && count < ROWS) return null;
        return padded(flow(8, enabled(small("Newer", "chevron-left", () -> { taskOffset -= ROWS; refresh(); }), taskOffset > 0), enabled(small("Older", "chevron-right", () -> { taskOffset += ROWS; refresh(); }), count == ROWS)), 9, 14, 9, 14);
    }

    private JPanel taskCard(JsonObject t) {
        String number = val(t, "room_number"), status = val(t, "status"), id = val(t, "id"), done = val(t, "completed_at");
        JsonObject room = rooms.stream().filter(r -> val(r, "roomNumber").equals(number)).findFirst().orElse(null);
        JPanel c = card(12, plaque("Room " + number, room == null ? "" : readable(val(room, "roomType"))), para(val(t, "description"), bold(BODY), "text"),
                fact("Task", atEnd(status.equals("OPEN") ? new Chip("To start", "warn", null) : status.equals("IN_PROGRESS") ? new Chip("Under way", "info", null) : new Chip("Finished", "good", null))),
                facts(9, "Priority", readable(val(t, "priority")), "Given to", Stays.or(val(t, "assignee"), "Nobody yet"), "Added", displayTimestamp(val(t, "created_at")), "Finished", done.isEmpty() ? "" : displayTimestamp(done)));
        if (room != null) c.add(fact("Room status", atEnd(Stays.room(val(room, "status")))));
        JPanel buttons = clear(new Fluid.Cells(8, 118, 2));
        if (status.equals("OPEN")) buttons.add(main("Start", "play", () -> assign(t)));
        if (status.equals("IN_PROGRESS")) buttons.add(main("Finish", "check", () -> {
            say("");
            Sheet.ask(desk, "Is this finished?", val(t, "description") + ", room " + number + ".", "Finish task", false, operation("task-update", pairs("id", id, "status", "COMPLETED", "assignee", val(t, "assignee"))), d -> saved("The task is finished.", ""));
        }));
        buttons.add(outline("See room", "bed-double", () -> { chosen = number; state = 0; type.setSelectedIndex(0); tab(0); }));
        c.add(buttons);
        if (status.equals("IN_PROGRESS")) c.add(clear(new Fluid.Flow(0, .5), link("Change person", "user", () -> assign(t))));
        return c;
    }

    private void assign(JsonObject t) {
        boolean starting = val(t, "status").equals("OPEN");
        JTextField who = input(val(t, "assignee"), 120);
        Sheet s = new Sheet(desk, starting ? "Start this task" : "Change person", "Room " + val(t, "room_number") + ", " + val(t, "description"), 440);
        s.put(field("Give to (name, optional)", who));
        say("");
        s.onSave(starting ? "Start" : "Save", false, () -> s.send(operation("task-update", pairs("id", val(t, "id"), "status", "IN_PROGRESS", "assignee", who.getText().strip())), d -> saved(starting ? "The task is under way." : "The person is changed.", "")));
        s.open();
    }

    private void taskForm(JsonObject room, String fixed) {
        String[] choices = new String[rooms.size() * 2 + 2];
        choices[0] = "";
        choices[1] = "Choose…";
        for (int i = 0; i < rooms.size(); i++) { choices[i * 2 + 2] = val(rooms.get(i), "roomId"); choices[i * 2 + 3] = val(rooms.get(i), "roomNumber"); }
        Pick which = new Pick(room == null ? "" : val(room, "roomId"), choices), kind = new Pick(fixed == null ? "HOUSEKEEPING" : fixed, "HOUSEKEEPING", "Cleaning", "MAINTENANCE", "Repair", "GUEST_REQUEST", "Guest request"), priority = new Pick("NORMAL", "NORMAL", "Normal", "HIGH", "High", "URGENT", "Urgent");
        JTextField what = input("", 240), who = input("", 120);
        Sheet s = new Sheet(desk, "Add a task", room == null ? null : "Room " + val(room, "roomNumber"), 470);
        s.put(room == null ? field("Room", which) : null, field("Kind of work", kind), field("What needs doing?", what), field("Priority", priority), field("Give to (name, optional)", who),
                note("A room with a repair can still be booked. " + (desk.admin() ? "To stop bookings, take it out of use." : "Only an administrator can take it out of use."), "info"));
        say("");
        s.onSave("Add", false, () -> {
            if (which.value().isEmpty()) throw new Mistake("Choose the room.");
            s.send(operation("task-create", pairs("roomId", which.value(), "kind", kind.value(), "description", needed(what, "Say what needs doing."), "priority", priority.value(), "assignee", who.getText().strip())), d -> saved("The task is added.", ""));
        });
        s.open();
    }

    /* ---- Supplies ---- */

    private void drawSupplies() {
        swap(tools, ends(flow(10, csvLink("supplies", () -> work)), desk.admin() ? main("Add an item", "plus", () -> itemForm(null)) : new JLabel()));
        JPanel lines = stack(0);
        for (JsonObject i : work) {
            String state = val(i, "status");
            JPanel line = padded(clear(new Fluid.Cols(14, 2, 1, 1, 128, 0).middle()), 10, 18, 10, 14);
            line.add(stack(-1, strong(val(i, "name")), muted(val(i, "category") + ", " + val(i, "sku"))));
            line.add(stack(-1, muted("In store"), strong(whole(i, "stock") + " " + val(i, "unit"))));
            line.add(stack(-1, muted("Reorder at"), text(val(i, "reorder_level"))));
            line.add(clear(new Fluid.Flow(0), state.equals("OUT_OF_STOCK") ? new Chip("Out of stock", "bad", null) : state.equals("LOW_STOCK") ? new Chip("Running low", "warn", null) : new Chip("Enough", "good", null)));
            line.add(flow(6, small("Add or remove", null, () -> stockForm(i)), desk.admin() ? link("Edit", "pencil", () -> itemForm(i)) : null));
            lines.add(line);
            lines.add(rule("border"));
        }
        body(padded(clear(new BorderLayout(), framed(work.isEmpty() ? empty("package", "No supplies are listed yet.") : lines, turner(work.size()))), 0, 29, 20, 29));
    }

    private void drawMovements() {
        swap(tools, flow(10, csvLink("stock-history", () -> work)));
        JPanel lines = stack(0);
        for (JsonObject m : work) {
            long delta = whole(m, "delta");
            JPanel line = padded(clear(new Fluid.Cols(14, 1.3, 90, 2, 1).middle()), 11, 18, 11, 18);
            line.add(stack(-1, strong(val(m, "name")), muted(val(m, "sku"))));
            line.add(words((delta > 0 ? "+" : "−") + Math.abs(delta), bold(17), delta > 0 ? "good-ink" : "bad-ink"));
            line.add(text(val(m, "reason")));
            line.add(stack(-1, right(muted(displayTimestamp(val(m, "created_at")))), right(muted("Staff no. " + val(m, "actor_id")))));
            lines.add(line);
            lines.add(rule("border"));
        }
        body(padded(clear(new BorderLayout(), framed(work.isEmpty() ? empty("history", "No stock has moved yet.") : lines, turner(work.size()))), 0, 29, 20, 29));
    }

    private void itemForm(JsonObject i) {
        boolean fresh = i == null;
        JTextField name = input(fresh ? "" : val(i, "name"), 120), category = input(fresh ? "" : val(i, "category"), 60), code = input(fresh ? "" : val(i, "sku"), 40), unit = input(fresh ? "pcs" : val(i, "unit"), 30), reorder = input(fresh ? "10" : val(i, "reorder_level"), 7);
        Sheet s = new Sheet(desk, fresh ? "Add an item" : "Edit item", fresh ? null : val(i, "name"), 460);
        s.put(field("Item name", name), field("Category", category), field("Item code", code), field("Counted in", unit), field("Reorder when stock falls to", reorder));
        say("");
        s.onSave(fresh ? "Add item" : "Save changes", false, () -> s.send(operation("inventory-save", pairs("id", fresh ? "" : val(i, "id"), "name", needed(name, "Enter the item's name."), "category", needed(category, "Enter a category."), "sku", needed(code, "Enter the item code."), "unit", needed(unit, "Say how it is counted."), "reorderLevel", "" + count(reorder, 0, 1000000, "Enter the reorder level as a whole number."))), d -> saved(fresh ? "The item is added." : "The item is changed.", "")));
        s.open();
    }

    private void stockForm(JsonObject i) {
        long now = whole(i, "stock");
        String unit = val(i, "unit");
        Answers way = new Answers(2, 0, "Add", "Remove");
        JTextField many = input("", 7), why = input("", 240);
        Sheet s = new Sheet(desk, "Add or remove stock", val(i, "name") + ", " + now + " " + unit + " now", 440);
        s.put(way, field("How many? (" + unit + ")", many), field("Reason", why));
        say("");
        s.onSave("Continue", false, () -> {
            int n = count(many, 1, 1000000, "Enter how many, as a whole number.") * (way.chosen() == 0 ? 1 : -1);
            String reason = needed(why, "Say why the stock changed.");
            if (now + n < 0) throw new Mistake("Only " + now + " " + unit + " are in store.");
            s.dispose();
            Sheet.ask(desk, n > 0 ? "Add this stock?" : "Remove this stock?", val(i, "name") + " goes from " + now + " to " + (now + n) + " " + unit + ".", n > 0 ? "Add stock" : "Remove stock", false, operation("stock", pairs("itemId", val(i, "id"), "delta", "" + n, "reason", reason)), d -> saved("The stock is changed.", ""));
        });
        s.open();
    }
}
