package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import api.HotelApi;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.*;
import java.awt.geom.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/** The guest registry, and one guest's page with every stay. */
final class GuestsView extends Page {
    private final JTextField find;
    private final Words count = muted(" ");
    private String query = "", chosen = "";
    private int offset;
    private JsonObject opened;
    private final Pick years = new Pick("", years()), states = new Pick("", "", "Any", "CONFIRMED", "Confirmed", "CHECKED_IN", "Checked in", "CHECKED_OUT", "Checked out", "CANCELLED", "Cancelled");
    private int stayOffset;

    GuestsView(ConnectedWorkspace desk) {
        super(desk);
        find = search("Name, email or phone", "", 330, q -> {
            if (q.equals(query)) return;
            query = q;
            offset = 0;
            load();
        });
        years.onPick(y -> { stayOffset = 0; loadStays(); });
        states.onPick(s -> { stayOffset = 0; loadStays(); });
        registryHead();
        body(padded(stack(0, waiting(7)), 0, 29, 0, 29));
    }

    private static String[] years() {
        String[] all = new String[14];
        all[0] = "";
        all[1] = "Any";
        for (int i = 0; i < 6; i++) all[2 + i * 2] = all[3 + i * 2] = String.valueOf(today().getYear() + 1 - i);
        return all;
    }

    private void registryHead() {
        swap(head, clear(new Fluid.Cols(12, 1, 0, 0, 0).middle(), stack(0, title("Guest registry", 33), count), find, named(outline("", "refresh-cw", this::refresh), "Refresh"), main("Add guest", "user-plus", () -> form(desk, null, g -> { saved(val(g, "fullName") + " is added.", ""); }))), messages());
    }

    @Override void show(String what) {
        query = what;
        find.setText(what);
    }

    @Override void refresh() { if (opened == null) load(); else loadStays(); }

    private void load() {
        int at = offset;
        String q = query;
        fetch("guests", () -> {
            JsonArray page = desk.api.guests(q, at);
            // One more row says whether there is a next page.
            return new Object[] {list(page), page.size() == ROWS && desk.api.guests(q, at + ROWS).size() > 0};
        }, found -> {
            if (opened != null) return;
            @SuppressWarnings("unchecked") List<JsonObject> rows = (List<JsonObject>) found[0];
            draw(rows, (Boolean) found[1]);
        });
    }

    private void draw(List<JsonObject> rows, boolean more) {
        count.setText(rows.isEmpty() ? "Choose a guest to see their details or book a room." : (more || offset > 0 ? "Guests " + (offset + 1) + " to " + (offset + rows.size()) : many(rows.size(), "guest")) + ". Choose a guest to see their details or book a room.");
        if (rows.isEmpty()) {
            JPanel none = clear(new BorderLayout(), framed(empty("users-round", query.isEmpty() ? "No guests yet. Add the first one." : "No guest matches."), null));
            body(padded(none, 0, 29, 20, 29));
            return;
        }
        JsonObject shown = rows.stream().filter(g -> val(g, "customerId").equals(chosen)).findFirst().orElse(rows.get(0));
        chosen = val(shown, "customerId");
        JPanel lines = stack(0), side = stack(0, profile(shown));
        for (JsonObject g : rows) lines.add(row(g, g == shown, lines, side));
        JPanel foot = padded(clear(new Fluid.Cols(8, 1, 0, 0).middle(), muted((offset + 1) + "–" + (offset + rows.size())),
                enabled(named(small("", "chevron-left", () -> turn(-ROWS)), "Previous page"), offset > 0), enabled(named(small("", "chevron-right", () -> turn(ROWS)), "Next page"), more)), 8, 18, 8, 12);
        body(split(framed(lines, more || offset > 0 ? foot : null), side));
    }

    private void turn(int by) {
        offset = Math.max(0, offset + by);
        chosen = "";
        load();
    }

    private Row row(JsonObject g, boolean on, JPanel lines, JPanel side) {
        String id = val(g, "customerId"), phone = val(g, "phone"), email = val(g, "email"), address = val(g, "address");
        Row[] self = new Row[1];
        self[0] = new Row(new Fluid.Cols(15, 0, 1, 0).middle(), val(g, "fullName") + ", " + phone + ", " + email, on, () -> {
            chosen = id;
            for (Component c : lines.getComponents()) ((Row) c).on(c == self[0]);
            swap(side, profile(g));
        }) {
            @Override void background(Graphics2D p) {
                if (on() || hot()) { p.setColor(tone(on() ? "band" : "subtle")); p.fillRect(0, 0, getWidth(), getHeight()); }
                p.setColor(tone(on() ? "gold" : "border"));
                p.fillRect(0, getHeight() - 1, getWidth(), 1);
                if (on()) p.fillRect(0, 0, 4, getHeight());
            }
        };
        self[0].setBorder(pad(10, 20, 11, 16));
        self[0].add(monogram(val(g, "fullName"), 50, false));
        JPanel about = stack(0, strong(val(g, "fullName")));
        if (!address.isEmpty()) about.add(muted(address));
        about.add(words(phone + (phone.isEmpty() || email.isEmpty() ? "" : "  •  ") + email, sans(14.5), "text"));
        self[0].add(about);
        self[0].add(sample("GUEST", id) == null ? new JLabel() : sample("GUEST", id));
        return self[0];
    }

    /** The navy top of a guest's card, with the gold corner lines. */
    private static JPanel navy(LayoutManager layout) {
        JPanel p = new JPanel(layout) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D q = pen(g);
                int w = getWidth(), h = getHeight();
                q.setPaint(new GradientPaint(0, 0, NAVY_DEEP, w, h, new Color(0x163A58)));
                q.fill(new RoundRectangle2D.Double(0, 0, w, h + 12, 18, 18));
                q.setColor(fade(CHAMPAGNE, .5));
                for (int side : new int[] {0, 1}) {
                    AffineTransform was = q.getTransform();
                    if (side == 1) { q.translate(w, 0); q.scale(-1, 1); }
                    q.draw(new Rectangle2D.Double(12, 12, 9, 9));
                    q.draw(new Line2D.Double(21, 16.5, 74, 16.5));
                    q.draw(new Line2D.Double(16.5, 21, 16.5, 74));
                    q.draw(new Line2D.Double(21, 21.5, 50, 21.5));
                    q.draw(new Line2D.Double(21.5, 21, 21.5, 50));
                    q.setTransform(was);
                }
                q.dispose();
            }
        };
        p.setOpaque(false);
        return p;
    }

    private static JPanel contact(String icon, String name, String value) {
        return padded(clear(new Fluid.Cols(14, 0, 1).middle(), new JLabel(Icons.of(icon, 19, "gold-ink")), stack(-1, muted(name), para(value.isEmpty() ? "Not given" : value, sans(BODY), "text"))), 12, 0, 12, 0);
    }

    private JPanel profile(JsonObject g) {
        Card c = padded(new Card(new Fluid.Stack(0), "surface", "border", 9), 1, 1, 18, 1);
        JPanel top = padded(navy(new Fluid.Stack(3)), 26, 20, 20, 20);
        top.add(clear(new Fluid.Flow(0, .5), monogram(val(g, "fullName"), 92, true)));
        top.add(centre(words(val(g, "fullName"), serif(24), "white")));
        top.add(centre(words("Guest #" + val(g, "customerId"), sans(BODY), "nav")));
        c.add(top);
        c.add(padded(stack(0, contact("phone", "Phone", val(g, "phone")), rule("gold-line"), contact("mail", "Email", val(g, "email")), rule("gold-line"), contact("map-pin", "Address", val(g, "address"))), 6, 24, 8, 24));
        c.add(padded(clear(new Fluid.Cells(10, 110, 2), main("Book a room", null, () -> desk.open("New booking", g)), outline("Details", null, () -> openGuest(g))), 0, 24, 4, 24));
        return c;
    }

    /* ---- One guest ---- */

    private void openGuest(JsonObject g) {
        opened = g;
        stayOffset = 0;
        say("");
        swap(head, link("Guest registry", "arrow-left", () -> {
            opened = null;
            say("");
            registryHead();
            load();
        }), messages());
        body(open(waiting(5)));
        loadStays();
    }

    private void loadStays() {
        JsonObject g = opened;
        if (g == null) return;
        var filters = pairs("customerId", val(g, "customerId"), "year", years.value(), "status", states.value());
        int at = stayOffset;
        fetch("stays", () -> bookings(filters, at), s -> { if (opened == g) drawGuest(g, s); });
    }

    private void drawGuest(JsonObject g, Slice s) {
        JPanel band = padded(navy(new Fluid.Cols(20, 0, 1, 0).middle()), 22, 30, 22, 30);
        band.add(monogram(val(g, "fullName"), 88, true));
        band.add(stack(1, words(val(g, "fullName"), serif(29), "white"), words("Guest #" + val(g, "customerId"), sans(BODY), "nav")));
        band.add(press(new Btn("Book a room", null, Look.DARK, 42), () -> desk.open("New booking", g)));
        JPanel left = card(0, ends(strongTitle("Contact"), link("Edit details", "pencil", () -> form(desk, g, changed -> {
            opened = changed;
            saved(val(changed, "fullName") + "'s details are changed.", "");
        }))), contact("phone", "Phone", val(g, "phone")), rule("gold-line"), contact("mail", "Email", val(g, "email")), rule("gold-line"), contact("map-pin", "Address", val(g, "address")));
        JPanel right = stack(12, clear(new Fluid.Cols(10, 1, 0, 0).middle(), flow(8, strongTitle("Stays"), muted(String.valueOf(s.total()))), filter("Year", years), filter("Status", states)), rule("gold-line"));
        if (s.rows().isEmpty()) right.add(empty("calendar-days", years.value().isEmpty() && states.value().isEmpty() ? "No stays yet." : "No stays match."));
        for (JsonObject b : s.rows()) right.add(stayCard(b));
        if (s.total() > ROWS) right.add(pager(s, "stays", o -> { stayOffset = o; loadStays(); }));
        body(open(band, clear(new Fluid.Cols(24, 1, 1.75).under(720), left, right)));
    }

    private static Words strongTitle(String s) { return words(s, bold(19), "text"); }

    private JPanel stayCard(JsonObject b) {
        String id = val(b, "booking_id"), tone = switch (Stays.status(b)) { case "CONFIRMED" -> "good"; case "CHECKED_IN" -> "info"; default -> "plain"; };
        boolean issued = !val(b, "invoice_id").isEmpty();
        JPanel links = flow(16, link("Booking #" + id, null, () -> desk.open("Front desk", "booking:" + id)), link("Open bill", null, () -> desk.open("Billing", "bill:" + id)));
        if (issued) links.add(link("View invoice", null, () -> InvoiceSheet.open(this, Long.parseLong(id))));
        JPanel box = card(7, ends(strong("Room " + val(b, "room_number") + ", " + readable(val(b, "room_type")).toLowerCase(java.util.Locale.ENGLISH)), Stays.chips(b, sample("BOOKING", id))),
                ends(muted(nights(val(b, "check_in"), val(b, "check_out")) + ", " + many(whole(b, "guest_count"), "guest")), flow(5, muted(issued ? "Invoice total" : "Room total"), strong(rupees(val(b, issued ? "invoice_total" : "total_amount"))))), rule("border"), links);
        return clear(new Fluid.Stack(6), with(strong(stay(val(b, "check_in"), val(b, "check_out"))), dot(tone)), box);
    }

    /** Adds a guest, or changes one. */
    static void form(ConnectedWorkspace desk, JsonObject old, Consumer<JsonObject> done) {
        boolean fresh = old == null;
        JTextField name = input(fresh ? "" : val(old, "fullName"), 120), email = input(fresh ? "" : val(old, "email"), 254), phone = input(fresh ? "" : val(old, "phone"), 32), address = input(fresh ? "" : val(old, "address"), 255);
        Sheet s = new Sheet(desk, fresh ? "Add a guest" : "Edit guest details", fresh ? null : val(old, "fullName"), 470);
        s.put(field("Full name", name), field("Email", email), field("Phone (optional)", phone), field("Address (optional)", address));
        s.onSave(fresh ? "Add guest" : "Save changes", false, () -> {
            var in = new HotelApi.GuestInput(needed(name, "Enter the guest's name."), needed(email, "Enter the guest's email."), phone.getText().strip(), address.getText().strip());
            if (!in.email().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new Mistake("That email address doesn't look right.");
            s.send(() -> {
                if (fresh) return desk.api.createGuest(in);
                desk.api.updateGuest(whole(old, "customerId"), in);
                JsonObject now = old.deepCopy();
                now.addProperty("fullName", in.fullName());
                now.addProperty("email", in.email());
                now.addProperty("phone", in.phone());
                now.addProperty("address", in.address());
                return now;
            }, done);
        });
        s.open();
    }
}
