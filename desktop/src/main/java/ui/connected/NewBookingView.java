package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import api.HotelApi;
import com.google.gson.JsonObject;
import java.awt.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.*;

/** A new booking: who, when, and which of the rooms free for those dates. The best match comes first. */
final class NewBookingView extends Page {
    private final DateBox in = new DateBox(today(), false), out = new DateBox(today().plusDays(1), false);
    private final Pick guests = new Pick("2", numbers()), type = new Pick("ANY", RoomsView.types("ANY", "Any"));
    private final JTextField floor = input("", 3), budget = input("", 12);
    private final JPanel guestBox = stack(10), summary = stack(0), rooms = stack(8);
    private JsonObject guest, room;
    private int offset, guestTicket;
    private String askedFor = "";

    NewBookingView(ConnectedWorkspace desk, Object about) {
        super(desk);
        guest = about instanceof JsonObject g ? g : null;
        head.add(link("Front desk", "arrow-left", () -> desk.open("Front desk", null)));
        head.add(title("New booking", 33));
        head.add(messages());
        in.onChange(() -> {
            try {
                if (!out.date().isAfter(in.date())) out.set(in.date().plusDays(1));
            } catch (Mistake wrong) {
                // The search below says what is wrong with the dates.
            }
            first();
        });
        out.onChange(this::first);
        guests.onPick(n -> first());
        type.onPick(t -> first());
        floor.putClientProperty("JTextField.placeholderText", "Any");
        budget.putClientProperty("JTextField.placeholderText", "Any");
        Timer pause = new Timer(400, e -> first());
        pause.setRepeats(false);
        onChange(floor, pause::restart);
        onChange(budget, pause::restart);
        drawGuest();
        JPanel dates = clear(new Fluid.Cells(12, 140, 3), field("Arrives", in), field("Leaves", out), field("Guests", guests), field("Room type", type), field("Floor", floor), field("Highest price per night (₹)", budget));
        JPanel left = stack(18, card(12, step(1, "Guest"), guestBox), card(12, step(2, "Stay"), dates), card(12, step(3, "Room"), rooms));
        body(open(clear(new Fluid.Cols(22, 1.9, 1).under(760), left, summary)));
        drawSummary();
    }

    private static String[] numbers() {
        String[] all = new String[40];
        for (int i = 0; i < 20; i++) { all[i * 2] = String.valueOf(i + 1); all[i * 2 + 1] = many(i + 1, "guest"); }
        return all;
    }

    private static Component step(int n, String name) {
        JComponent mark = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                p.setColor(tone("action"));
                p.fillOval(0, 0, 26, 26);
                p.setColor(tone("on-action"));
                write(p, String.valueOf(n), bold(14), 13, 13);
                p.dispose();
            }
        };
        mark.setPreferredSize(new Dimension(27, 27));
        return flow(10, mark, words(name, bold(18), "text"));
    }

    @Override void refresh() { search(); }

    /* ---- Guest ---- */

    private void drawGuest() {
        if (guest != null) {
            swap(guestBox, clear(new Fluid.Cols(14, 0, 1, 0).middle(), monogram(val(guest, "fullName"), 46, false), stack(0, strong(val(guest, "fullName")), muted(val(guest, "phone") + (val(guest, "phone").isEmpty() ? "" : "  •  ") + val(guest, "email"))), link("Choose someone else", null, () -> { guest = null; drawGuest(); drawSummary(); })));
            return;
        }
        JPanel found = stack(0);
        JTextField find = ConnectedUi.search("Guest's name, email or phone", "", 300, q -> findGuests(q, found));
        swap(guestBox, clear(new Fluid.Cols(10, 1, 0).middle(), find, outline("Add guest", "user-plus", () -> GuestsView.form(desk, null, this::choose))), found);
        findGuests("", found);
    }

    private void choose(JsonObject g) {
        guest = g;
        drawGuest();
        drawSummary();
    }

    private void findGuests(String q, JPanel found) {
        int ticket = ++guestTicket;
        fetch("guests", () -> list(desk.api.guests(q, 0)), people -> {
            if (ticket != guestTicket || guest != null) return;
            found.removeAll();
            for (JsonObject g : people.subList(0, Math.min(5, people.size()))) {
                Row r = padded(new Row(new Fluid.Cols(12, 0, 1).middle(), val(g, "fullName"), false, () -> choose(g)), 7, 8, 8, 8);
                r.add(monogram(val(g, "fullName"), 38, false));
                r.add(stack(-1, strong(val(g, "fullName")), muted(val(g, "phone") + (val(g, "phone").isEmpty() ? "" : "  •  ") + val(g, "email"))));
                found.add(r);
            }
            if (people.isEmpty()) found.add(padded(muted("No guest matches. Add them as a new guest."), 8, 8, 8, 8));
            if (people.size() > 5) found.add(padded(muted("Type more of the name to find others."), 8, 8, 0, 8));
            found.revalidate();
            found.repaint();
        });
    }

    /* ---- Rooms ---- */

    private void first() { offset = 0; search(); }

    private Map<String, String> wishes() {
        LocalDate a = in.date(), b = out.date();
        checkStay(a, b);
        String level = floor.getText().isBlank() ? "-1" : String.valueOf(count(floor, 0, 200, "Enter a floor from 0 to 200, or leave it empty."));
        String most = budget.getText().isBlank() ? "9999999999.99" : amount(budget, "0.01", "9999999999.99", "Enter the highest price as a number, or leave it empty.").toPlainString();
        return pairs("from", a.toString(), "to", b.toString(), "guests", guests.value(), "budget", most, "floor", level, "type", type.value());
    }

    private void search() {
        Map<String, String> ask;
        try {
            ask = wishes();
        } catch (Mistake wrong) {
            room = null;
            askedFor = "";
            swap(rooms, note(wrong.getMessage(), "bad"));
            drawSummary();
            return;
        }
        if (!ask.toString().equals(askedFor)) room = null;
        askedFor = ask.toString();
        drawSummary();
        ask.put("offset", String.valueOf(offset));
        if (rooms.getComponentCount() == 0) swap(rooms, waiting(3));
        fetch("rooms", () -> rows("allocation", ask), this::drawRooms);
    }

    private void drawRooms(List<JsonObject> found) {
        rooms.removeAll();
        String wantedType = type.value(), wantedFloor = floor.getText().strip();
        for (JsonObject r : found) {
            boolean match = (wantedType.equals("ANY") || wantedType.equals(val(r, "room_type"))) && (wantedFloor.isEmpty() || wantedFloor.equals(val(r, "floor")));
            Tile[] self = new Tile[1];
            self[0] = padded(new Tile(new Fluid.Cols(14, 0, 1, 0, 0).middle(), "Room " + val(r, "room_number"), room != null && val(room, "room_id").equals(val(r, "room_id")), () -> {
                room = r;
                for (Component c : rooms.getComponents()) if (c instanceof Tile t) t.on(t == self[0]);
                drawSummary();
            }), 10, 12, 10, 14);
            self[0].add(plate(val(r, "room_number")));
            self[0].add(stack(0, strong(readable(val(r, "room_type"))), muted("Floor " + val(r, "floor") + ", sleeps " + val(r, "capacity") + (wantedType.equals("ANY") && wantedFloor.isEmpty() || match ? "" : ". Not quite what was asked for"))));
            self[0].add(val(r, "status").equals("AVAILABLE") ? new Chip("Ready now", "good", null) : Stays.room(val(r, "status")));
            self[0].add(stack(-1, right(words(rupees(val(r, "stay_total")), bold(17), "text")), right(muted(rupees(val(r, "price")) + " a night"))));
            rooms.add(self[0]);
        }
        if (found.isEmpty()) rooms.add(empty("bed-double", offset > 0 ? "No more rooms." : "No room fits. Try other dates, a higher price or fewer guests."));
        if (offset > 0 || found.size() == ROWS) rooms.add(flow(8, enabled(small("Previous", "chevron-left", () -> { offset -= ROWS; search(); }), offset > 0), enabled(small("More rooms", "chevron-right", () -> { offset += ROWS; search(); }), found.size() == ROWS)));
        rooms.revalidate();
        rooms.repaint();
    }

    /* ---- Before booking ---- */

    private void drawSummary() {
        String dates = "Choose the dates", nights = "";
        try {
            checkStay(in.date(), out.date());
            dates = stay(in.date().toString(), out.date().toString());
            nights = nights(in.date().toString(), out.date().toString());
        } catch (Mistake wrong) {
            // Said beside the rooms.
        }
        Btn book = main("Book this room", "check", this::book);
        book.setEnabled(guest != null && room != null);
        swap(summary, new Paper(true, 11, centre(title("Your booking", 24)), rule("gold-line"),
                facts(10, "Guest", guest == null ? "Not chosen yet" : val(guest, "fullName"), "Stay", dates, "Nights", nights, "Guests", guests.value(), "Room", room == null ? "Not chosen yet" : val(room, "room_number") + ", " + readable(val(room, "room_type")).toLowerCase(Locale.ENGLISH), "Rate per night", room == null ? "" : rupees(val(room, "price"))),
                rule("gold-line"), ends(strong("Room total"), words(room == null ? "–" : rupees(val(room, "stay_total")), bold(22), "text")), muted("Before tax and extras."), book));
    }

    private void book() {
        JsonObject g = guest, r = room;
        if (g == null || r == null) return;
        try {
            if (!wishes().toString().equals(askedFor)) { first(); return; }
        } catch (Mistake wrong) {
            first();
            return;
        }
        var ask = new HotelApi.BookingInput(whole(r, "room_id"), whole(g, "customerId"), in.date().toString(), out.date().toString(), Integer.parseInt(guests.value()));
        Sheet.ask(desk, "Book room " + val(r, "room_number") + " for " + val(g, "fullName") + "?", stay(ask.checkIn(), ask.checkOut()) + ", " + nights(ask.checkIn(), ask.checkOut()) + ", " + many(ask.guestCount(), "guest") + ". The room comes to " + rupees(val(r, "stay_total")) + " before tax.", "Book room", false, () -> desk.api.createBooking(ask), b -> {
            Sheet s = new Sheet(desk, "The room is booked", "Booking #" + val(b, "bookingId"), 440);
            s.put(para(val(g, "fullName") + " has room " + val(r, "room_number") + " for " + stay(ask.checkIn(), ask.checkOut()) + ". The room total is " + rupees(val(b, "totalAmount")) + ".", sans(BODY), "text"));
            s.button(main("See the booking", null, s::dispose));
            s.open();
            desk.open("Front desk", "booking:" + val(b, "bookingId"));
        });
    }
}
