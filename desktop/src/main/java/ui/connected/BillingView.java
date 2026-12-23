package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.JsonObject;
import java.awt.*;
import java.awt.geom.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.Timer;

/** Billing: every bill, one guest's folio with its payments, the issued invoices and, for administrators, the services. */
final class BillingView extends Page {
    private static final String[] PAID = {"", "PENDING", "PARTIAL", "PAID", "REFUNDED"}, METHODS = {"CASH", "UPI", "CREDIT_CARD", "DEBIT_CARD", "NET_BANKING"};
    private static final int BILLS = 0, FOLIO = 1, INVOICES = 2, SERVICES = 3;

    private final Tabs tabs;
    private final JPanel tools = stack(12);
    private final JTextField find;
    private final DateBox from = new DateBox(null, true), to = new DateBox(null, true);
    private final Integer[] counts = new Integer[PAID.length];
    private String query = "", chosen = "", folio = "";
    private int tab, paid, offset;

    BillingView(ConnectedWorkspace desk) {
        super(desk);
        tabs = desk.admin() ? new Tabs(0, this::tab, "All bills", "Open a bill", "Invoices", "Services and prices") : new Tabs(0, this::tab, "All bills", "Open a bill", "Invoices");
        find = search("Guest, phone, room or booking number", "", 330, q -> {
            if (q.equals(query)) return;
            query = q;
            offset = 0;
            refresh();
        });
        from.onChange(() -> { offset = 0; refresh(); });
        to.onChange(() -> { offset = 0; refresh(); });
        head.add(title("Billing", 33));
        head.add(tabLine(tabs, refreshLink()));
        head.add(messages());
        head.add(tools);
        waitHere();
        drawTools();
    }

    private void waitHere() { body(padded(stack(0, waiting(7)), 0, 29, 0, 29)); }

    @Override void show(String what) {
        if (what.startsWith("bill:")) {
            folio = what.substring(5);
            tab = FOLIO;
            tabs.choose(tab);
            drawTools();
        } else find.setText(query = what);
    }

    private void tab(int i) {
        if (i == FOLIO && tab == FOLIO) folio = "";
        tab = i;
        tabs.choose(i);
        offset = 0;
        chosen = "";
        query = "";
        find.setText("");
        say("");
        waitHere();
        drawTools();
        refresh();
    }

    private void openBill(String booking) {
        folio = booking;
        tab(FOLIO);
    }

    private void drawTools() {
        if (tab == BILLS) {
            Object[] strip = new Object[PAID.length * 3];
            String[] names = {"All bills", "Not paid", "Part paid", "Paid", "Refunded"}, tones = {null, "warn", "info", "good", "plain"};
            for (int i = 0; i < PAID.length; i++) { strip[i * 3] = names[i]; strip[i * 3 + 1] = tones[i]; strip[i * 3 + 2] = counts[i]; }
            JPanel line = counts(paid, i -> { paid = i; offset = 0; chosen = ""; drawTools(); load(); }, strip);
            // Redrawing the search box while someone types in it would lose their place.
            if (tools.getComponentCount() == 2 && tools.isAncestorOf(find)) { tools.remove(0); tools.add(line, 0); tools.revalidate(); tools.repaint(); }
            else swap(tools, line, flow(10, find));
        } else if (tab == INVOICES) {
            if (tools.getComponentCount() != 1 || !tools.isAncestorOf(find)) swap(tools, flow(10, find, filter("From", from), filter("Until", to)));
        } else if (tab == FOLIO && folio.isEmpty()) {
            if (tools.getComponentCount() != 1 || !tools.isAncestorOf(find)) swap(tools, strongTitle("Whose bill?"), flow(10, find));
        } else swap(tools);
        tools.setVisible(tools.getComponentCount() > 0);
    }

    private static Words strongTitle(String s) { return words(s, serif(22), "text"); }

    @Override void refresh() {
        if (tab == SERVICES) loadServices();
        else if (tab == FOLIO && !folio.isEmpty()) loadFolio();
        else {
            if (tab == BILLS) {
                String q = query;
                fetch("counts", () -> {
                    int[] n = new int[PAID.length];
                    for (int i = 0; i < n.length; i++) n[i] = (int) whole(rows("folios-count", counting(q, PAID[i])).get(0), "total");
                    return n;
                }, n -> {
                    for (int i = 0; i < n.length; i++) counts[i] = n[i];
                    if (tab == BILLS) drawTools();
                });
            }
            load();
        }
    }

    private static Map<String, String> counting(String query, String paid) {
        Map<String, String> f = looking(query);
        if (!paid.isEmpty()) f.put("paymentStatus", paid);
        return f;
    }

    /* ---- Lists ---- */

    private void load() {
        int now = tab, at = offset;
        Map<String, String> filters = looking(query);
        if (tab == BILLS && paid > 0) filters.put("paymentStatus", PAID[paid]);
        if (tab == INVOICES) {
            filters.put("invoicedOnly", "true");
            try {
                LocalDate a = from.date(), b = to.date();
                if (a != null && b != null && b.isBefore(a)) throw new Mistake("The end date is before the start date.");
                if (a != null) filters.put("from", a.toString());
                if (b != null) filters.put("to", b.toString());
            } catch (Mistake wrong) {
                body(padded(stack(0, note(wrong.getMessage(), "bad")), 0, 29, 0, 29));
                return;
            }
        }
        fetch("list", () -> bookings(filters, at), s -> {
            if (tab != now || tab == FOLIO && !folio.isEmpty()) return;
            offset = s.offset();
            draw(s);
        });
    }

    private void draw(Slice s) {
        if (s.rows().isEmpty()) {
            boolean narrowed = !query.isEmpty() || paid > 0 && tab == BILLS || tab == INVOICES && !(from.getText().isBlank() && to.getText().isBlank());
            body(padded(clear(new BorderLayout(), framed(empty(tab == INVOICES ? "file-text" : "receipt", narrowed ? tab == INVOICES ? "No invoices match." : "No bills match." : tab == INVOICES ? "No invoices have been issued yet." : "No bookings to bill yet."), null)), 0, 29, 20, 29));
            return;
        }
        if (tab == FOLIO) {
            JPanel lines = stack(0);
            for (JsonObject b : s.rows()) lines.add(entry(b, false, () -> openBill(val(b, "booking_id"))));
            body(padded(clear(new BorderLayout(), framed(lines, pager(s, "bookings", o -> { offset = o; load(); }))), 0, 29, 20, 29));
            return;
        }
        JsonObject first = s.rows().stream().filter(b -> val(b, "booking_id").equals(chosen)).findFirst().orElse(s.rows().get(0));
        chosen = val(first, "booking_id");
        JPanel lines = stack(0), side = stack(0);
        for (JsonObject b : s.rows()) {
            Row[] self = new Row[1];
            self[0] = entry(b, b == first, () -> {
                if (chosen.equals(val(b, "booking_id"))) return;
                chosen = val(b, "booking_id");
                for (Component c : lines.getComponents()) ((Row) c).on(c == self[0]);
                statement(b, side);
            });
            lines.add(self[0]);
        }
        statement(first, side);
        body(split(framed(lines, pager(s, tab == INVOICES ? "invoices" : "bills", o -> { offset = o; chosen = ""; load(); })), side));
    }

    private Row entry(JsonObject b, boolean on, Runnable pick) {
        boolean issued = !val(b, "invoice_id").isEmpty(), archive = tab == INVOICES;
        String id = val(b, "booking_id");
        Row r = padded(new Row(new Fluid.Cols(14, 92, 1, 0).middle(), val(b, "guest") + ", booking " + id, on, pick), 11, 18, 12, 18);
        r.add(archive ? stack(0, words(val(b, "invoice_number"), bold(14), "text"), muted("#" + id)) : stack(0, strong("#" + id), muted("Room " + val(b, "room_number"))));
        r.add(stack(3, strong(val(b, "guest")), muted(stay(val(b, "check_in"), val(b, "check_out"))), archive ? muted("Issued " + displayTimestamp(val(b, "issued_at"))) : Stays.chips(b, sample("BOOKING", id))));
        r.add(stack(0, right(words(rupees(val(b, issued ? "invoice_total" : "total_amount")), bold(17), "text")), right(muted(issued ? "Invoice total" : "Room, before tax"))));
        return r;
    }

    /** What this guest owes, in the server's figures, and the invoice once there is one. */
    private void statement(JsonObject b, JPanel side) {
        String id = val(b, "booking_id");
        long booking = whole(b, "booking_id");
        boolean issued = !val(b, "invoice_id").isEmpty(), archive = tab == INVOICES;
        JPanel figures = stack(9, waiting(2)), preview = stack(0);
        Paper paper = new Paper(true, 12, centre(title(archive ? "Invoice " + val(b, "invoice_number") : "Settlement statement", archive ? 20 : 22)),
                stack(0, centre(strong(val(b, "guest"))), centre(muted("Booking #" + id + ", room " + val(b, "room_number")))), rule("gold-line"), archive ? preview : null, figures,
                clear(new Fluid.Flow(7, .5), Stays.chips(b, null).getComponents()));
        if (issued) paper.add(archive ? main("View and print invoice", "file-text", () -> InvoiceSheet.open(this, booking)) : main("Open bill", "receipt", () -> openBill(id)));
        if (archive) paper.add(clear(new Fluid.Cells(8, 118, 2), outline("Download PDF", "download", () -> InvoiceSheet.download(this, booking)), outline("Open bill", "receipt", () -> openBill(id))));
        else if (issued) paper.add(outline("View invoice", "file-text", () -> InvoiceSheet.open(this, booking)));
        else paper.add(main("Open bill", "receipt", () -> openBill(id)));
        swap(side, paper);
        fetch("statement", () -> rows("bill", pairs("bookingId", id)).get(0), bill -> {
            if (!chosen.equals(id)) return;
            switch (val(bill, "status")) {
                case "NOT_OPEN" -> swap(figures, fact("Room, before tax", right(words(rupees(val(bill, "room_amount")), bold(19), "text"))), para("No bill has been started for this booking yet."));
                case "CANCELLED" -> swap(figures, para("This booking was cancelled, so there is nothing to bill."));
                default -> swap(figures, balance(bill), rule("gold-line"), figures(bill));
            }
            side.revalidate();
        });
        if (!archive) return;
        // Moving quickly through the list should not make the server draw every invoice on the way.
        Timer pause = new Timer(300, e -> {
            if (!chosen.equals(id) || tab != INVOICES) return;
            fetch("preview", () -> InvoiceSheet.read(desk, booking), pdf -> {
                if (!chosen.equals(id) || pdf.pages().isEmpty()) return;
                JComponent page = InvoiceSheet.picture(pdf.pages().get(0), 180);
                page.setPreferredSize(new Dimension(180, 250));
                swap(preview, page);
                side.revalidate();
            });
        });
        pause.setRepeats(false);
        pause.start();
    }

    /* ---- Figures ---- */

    private static JPanel balance(JsonObject bill) {
        BigDecimal due = number(bill, "due");
        return ends(strong(due.signum() < 0 ? "To give back" : "Outstanding balance"), words(rupees(due.abs()), bold(20), due.signum() == 0 ? "good-ink" : "text"));
    }

    private static JPanel figures(JsonObject bill) {
        JPanel p = stack(10);
        if (!val(bill, "subtotal").isEmpty()) {
            p.add(fact("Charges", rupees(val(bill, "subtotal"))));
            if (number(bill, "discount").signum() > 0) p.add(fact("Discount", "−" + rupees(val(bill, "discount"))));
            p.add(fact("Tax", rupees(val(bill, "tax"))));
        }
        p.add(rule("gold-line"));
        p.add(ends(strong("Total payable"), strong(rupees(val(bill, "total")))));
        p.add(fact("Payments received", rupees(val(bill, "received"))));
        if (number(bill, "refunded").signum() > 0) p.add(fact("Refunded", rupees(val(bill, "refunded"))));
        return p;
    }

    /* ---- One folio ---- */

    private record Folio(JsonObject bill, List<JsonObject> lines, List<JsonObject> payments, JsonObject stay) {}

    private void loadFolio() {
        String id = folio;
        fetch("list", () -> {
            List<JsonObject> bill = rows("bill", pairs("bookingId", id)), stay = rows("folios", pairs("bookingId", id));
            return new Folio(bill.get(0), bill.subList(1, bill.size()), rows("payments", pairs("bookingId", id)), stay.get(0));
        }, f -> { if (tab == FOLIO && folio.equals(id)) drawFolio(f); });
    }

    @Override void onFailure(String what) {
        if (what.equals("list") && tab == FOLIO && !folio.isEmpty() && !((JComponent) getComponent(getComponentCount() - 1) instanceof JScrollPane)) body(open(card(8, link("Another bill", "arrow-left", this::another))));
    }

    private void another() { folio = ""; tab(FOLIO); }

    private void drawFolio(Folio f) {
        JsonObject bill = f.bill(), stay = f.stay();
        String id = folio, status = val(bill, "status"), guest = val(bill, "guest");
        boolean issued = status.equals("ISSUED");
        Card strip = padded(new Card(new Fluid.Cols(16, 0, 1, 0, 0).middle(), "surface", "border", 9), 11, 20, 11, 18);
        strip.add(monogram(guest, 50, false));
        strip.add(stack(0, words(guest, bold(18), "text"), flow(14, link("Booking #" + id, null, () -> desk.open("Front desk", "booking:" + id)), muted("Room " + Stays.or(val(bill, "room"), val(stay, "room_number"))), muted(stay(val(stay, "check_in"), val(stay, "check_out")) + ", " + nights(val(stay, "check_in"), val(stay, "check_out"))))));
        strip.add(Stays.chips(stay, issued && sample("INVOICE", val(bill, "invoice_id")) != null ? sample("INVOICE", val(bill, "invoice_id")) : sample("FOLIO", id)));
        strip.add(link("Another bill", "arrow-left", this::another));
        if (!issued && !status.equals("OPEN")) {
            body(open(strip, clear(new Fluid.Cols(0, 460), start(bill, stay))));
            return;
        }
        body(open(strip, clear(new Fluid.Cols(24, 1.8, 1).under(780), paper(f, issued), terminal(f, issued))));
    }

    private JPanel start(JsonObject bill, JsonObject stay) {
        if (val(bill, "status").equals("CANCELLED")) return new Paper(true, 12, centre(title("Nothing to bill", 24)), centred("This booking was cancelled."));
        boolean allowed = Set.of("CONFIRMED", "CHECKED_IN").contains(Stays.status(stay));
        return new Paper(true, 14, centre(title("No bill yet", 24)), centred("The room comes to " + rupees(val(bill, "room_amount")) + " before tax."),
                allowed ? main("Start the bill", "receipt", () -> {
                    say("");
                    desk.change(operation("open-folio", pairs("bookingId", folio)), d -> saved("Bill started.", ""), wrong -> { saved("", ""); wrong(wrong); });
                }) : centred("The guest has left, so a bill can no longer be started."));
    }

    private void wrong(String message) { JOptionPane.showMessageDialog(desk, message, "Not saved", JOptionPane.WARNING_MESSAGE); }

    private JPanel paper(Folio f, boolean issued) {
        JsonObject bill = f.bill();
        boolean inside = Stays.status(f.stay()).equals("CHECKED_IN");
        Icon emblem = Icons.emblem(39, "text");
        JPanel c = padded(card(12), 24, 30, 26, 30);
        JPanel tools = flow(12);
        if (!issued && desk.admin()) tools.add(link(number(bill, "discount").signum() > 0 ? "Change discount" : "Give a discount", null, () -> discount(bill)));
        if (!issued) tools.add(enabled(small("Add a charge", "plus", this::charge), inside));
        c.add(clear(new Fluid.Cols(16, 0, 1, 0).middle(), new JLabel(emblem), stack(0, title("Guest folio", 25), muted(issued ? "Invoice " + val(bill, "invoice_number") : "Booking #" + folio)), tools));
        if (!issued && !inside) c.add(muted("Services can be added after the guest checks in."));
        c.add(rule("gold-line"));
        if (val(bill, "structured_available").equals("false")) c.add(note(val(bill, "structured_note"), "info"));
        for (JsonObject l : f.lines()) {
            BigDecimal less = number(l, "discount");
            c.add(clear(new Fluid.Cols(14, 1, 0), stack(1, para(billLine(val(l, "description")), bold(BODY), "text"), para(rupees(val(l, "gross")) + (less.signum() > 0 ? ", less " + money(less.toPlainString()) + " discount" : "") + ", plus " + number(l, "tax_pct").stripTrailingZeros().toPlainString() + "% tax " + rupees(val(l, "tax")))), strong(rupees(val(l, "total")))));
            c.add(rule("border"));
        }
        c.add(figures(bill));
        c.add(rule("gold-line"));
        c.add(balance(bill));
        c.add(rule("gold-line"));
        c.add(padded(strong("Payments and invoice"), 10, 0, 0, 0));
        journey(f, issued, c);
        if (!val(bill, "snapshot").isEmpty()) c.add(clear(new Fluid.Flow(0), link("Text copy of the invoice", "file-text", () -> {
            Sheet s = new Sheet(desk, "Text copy of the invoice", val(bill, "invoice_number"), 620);
            s.put(para(val(bill, "snapshot"), sans(14.5), "text"));
            s.button(outline("Close", null, s::dispose));
            s.open();
        })));
        return c;
    }

    /** Only what the server has dated: each payment, and the invoice. */
    private void journey(Folio f, boolean issued, JPanel c) {
        List<JsonObject> events = new ArrayList<>(f.payments());
        if (issued) events.add(f.bill());
        if (events.isEmpty()) { c.add(muted("No payments yet.")); return; }
        events.sort(Comparator.comparing(e -> { var at = moment(val(e, e.has("payment_id") ? "payment_date" : "issued_at")); return at == null ? 0L : at.toEpochSecond(); }));
        for (JsonObject e : events) {
            boolean payment = e.has("payment_id");
            JPanel what = stack(1, strong(payment ? rupees(val(e, "amount")) + " by " + method(val(e, "payment_method")) : "Invoice issued"),
                    muted(payment ? "Receipt #" + val(e, "payment_id") + ", " + displayTimestamp(val(e, "payment_date")) : val(e, "invoice_number") + ", " + displayTimestamp(val(e, "issued_at"))));
            if (payment && !val(e, "transaction_id").isEmpty()) what.add(para(val(e, "transaction_id")));
            if (payment && number(e, "refunded").signum() > 0) what.add(with(words(rupees(val(e, "refunded")) + " of this was given back", sans(14.5), "warn-ink"), Icons.of("undo-2", 14, "warn-ink")));
            Component act = payment && !issued && desk.admin() && number(e, "refunded").compareTo(number(e, "amount")) < 0 ? link("Record a refund", null, () -> refund(e)) : payment ? sample("PAYMENT", val(e, "payment_id")) : null;
            c.add(clear(new Fluid.Cols(14, 0, 1, 0), new JLabel(Icons.of(payment ? "banknote" : "file-check-2", 20, payment ? "gold-ink" : "good-ink")), what, act == null ? new JLabel() : act));
        }
    }

    /* ---- Settlement ---- */

    private JPanel terminal(Folio f, boolean issued) {
        JsonObject bill = f.bill(), stay = f.stay();
        BigDecimal due = number(bill, "due"), total = number(bill, "total"), kept = number(bill, "received").subtract(number(bill, "refunded"));
        double share = total.signum() > 0 ? Math.max(0, Math.min(1, kept.doubleValue() / total.doubleValue())) : 1;
        // Never round an unpaid bill up to 100.
        int percent = share < 1 ? (int) Math.floor(share * 100) : 100;
        JPanel navy = new JPanel(new Fluid.Stack(7)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                int w = getWidth(), h = getHeight();
                p.setPaint(new GradientPaint(0, 0, NAVY_DEEP, w, h, new Color(0x163A58)));
                p.fill(new RoundRectangle2D.Double(0, 0, w, h + 12, 18, 18));
                p.setColor(GOLD);
                p.fillRect(0, h - 2, w, 2);
                p.dispose();
            }
        };
        navy.setOpaque(false);
        navy.setBorder(pad(22, 24, 20, 24));
        String sum = rupees(due.abs());
        navy.add(words(due.signum() < 0 ? "To give back" : "Outstanding balance", bold(BODY), "white"));
        navy.add(words(sum, bold(sum.length() > 13 ? 27 : 34), "champagne"));
        navy.add(clear(new Fluid.Cols(10, 1, 0), flow(6, words("Total payable", sans(BODY), "nav"), words(rupees(total), bold(BODY), "white")), flow(6, words("Paid", sans(BODY), "nav"), words(rupees(kept), bold(BODY), "white"))));
        JComponent bar = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                p.setColor(new Color(0x4A6480));
                p.fill(new RoundRectangle2D.Double(0, 0, getWidth(), 8, 8, 8));
                p.setColor(CHAMPAGNE);
                if (share > 0) p.fill(new RoundRectangle2D.Double(0, 0, Math.max(8, getWidth() * share), 8, 8, 8));
                p.dispose();
            }
        };
        bar.setPreferredSize(new Dimension(100, 8));
        navy.add(padded(clear(new BorderLayout(), bar), 5, 0, 2, 0));
        navy.add(words(percent + "% paid", sans(14), "nav"));

        JPanel work = padded(stack(14), 22, 24, 24, 24);
        if (!issued && due.signum() > 0) paymentForm(bill, due, work);
        if (due.signum() == 0) work.add(with(words(issued ? "Settled and closed" : "Nothing left to pay", bold(BODY), "good-ink"), Icons.of("circle-check", 20, "good-ink")));
        long booking = Long.parseLong(folio);
        if (issued) {
            work.add(main("View and print invoice", "file-text", () -> InvoiceSheet.open(this, booking)));
            if (Stays.status(stay).equals("CHECKED_IN")) work.add(outline("Go to check-out", "log-out", () -> desk.open("Front desk", "booking:" + booking)));
            work.add(outline("Download PDF", "download", () -> InvoiceSheet.download(this, booking)));
        } else {
            boolean inside = Stays.status(stay).equals("CHECKED_IN"), early = inside && day(stay, "check_out").isAfter(today());
            String until = displayDate(val(stay, "check_out"));
            String block = due.signum() > 0 ? "Take the full payment before issuing the invoice." : due.signum() < 0 ? "Extra money was paid. " + (desk.admin() ? "Record" : "An administrator has to record") + " the refund first." : !inside ? "The invoice can be issued once the guest has checked in." : "";
            Runnable issue = () -> {
                say("");
                Sheet.ask(desk, early ? "Is this guest leaving early?" : "Issue the invoice?", (early ? "They are booked until " + until + ", and the bill covers the whole booking. " : "") + "Check the charges first. Once the invoice is issued, nobody can change this bill.", "Issue invoice", false,
                        operation("finalize", pairs("bookingId", folio, "earlyDeparture", early ? "true" : "")), d -> saved("Invoice issued. The guest can be checked out now.", d));
            };
            String name = early ? "Issue early departure invoice" : "Issue invoice";
            work.add(block.isEmpty() ? main(name, "file-check-2", issue) : enabled(outline(name, "file-check-2", issue), false));
            if (!block.isEmpty()) work.add(para(block));
            else if (early) work.add(para("This guest is booked until " + until + ". Issue the invoice only if they leave now."));
        }
        Card all = padded(new Card(new Fluid.Stack(0), "surface", "border", 9), 1, 1, 1, 1);
        all.add(navy);
        all.add(work);
        return stack(0, all);
    }

    private void paymentForm(JsonObject bill, BigDecimal due, JPanel work) {
        JTextField sum = input(due.setScale(2, RoundingMode.HALF_UP).toPlainString(), 13), reference = input(desk.automaticReference(), 100);
        sum.setFont(bold(20));
        sum.putClientProperty("JTextField.leadingComponent", padded(words("₹", sans(18), "muted"), 0, 12, 0, 2));
        String[] names = Arrays.stream(METHODS).map(ConnectedValues::method).toArray(String[]::new);
        Answers how = new Answers(3, 0, names);
        JPanel trouble = stack(0);
        work.add(trouble);
        work.add(field("Payment amount", sum));
        work.add(field("Paid by", how));
        work.add(field("Receipt or transaction number", reference));
        work.add(main("Record payment", "banknote", () -> {
            swap(trouble);
            try {
                String amount = amount(sum, "0.01", due.toPlainString(), "Enter an amount up to " + rupees(due) + ".").toPlainString(), ref = needed(reference, "Enter the receipt or transaction number."), by = METHODS[how.chosen()];
                say("");
                Sheet.ask(desk, "Record payment?", rupees(amount) + " from " + val(bill, "guest") + ", paid by " + (by.equals("UPI") ? by : method(by).toLowerCase(Locale.ENGLISH)) + "." + (desk.isDemo() ? " This is a demo, no real money moves." : ""), "Record payment", false,
                        operation("payment", pairs("bookingId", folio, "method", by, "amount", amount, "reference", ref)), d -> saved(rupees(amount) + " recorded.", d));
            } catch (Mistake wrong) {
                swap(trouble, note(wrong.getMessage(), "bad"));
            }
        }));
        if (desk.isDemo()) work.add(muted("Demo: no real money moves."));
    }

    private void charge() {
        String id = folio;
        say("");
        fetch("services", () -> rows("catalog", pairs("limit", "100")).stream().filter(s -> val(s, "active").equals("true")).toList(), list -> {
            if (list.isEmpty()) { say("No services can be added yet. An administrator sets them up."); return; }
            String[] options = new String[list.size() * 2 + 2];
            options[0] = "";
            options[1] = "Choose…";
            for (int i = 0; i < list.size(); i++) {
                JsonObject s = list.get(i);
                options[i * 2 + 2] = val(s, "id");
                options[i * 2 + 3] = val(s, "name") + ", " + money(val(s, "price")) + " + " + number(s, "tax_pct").stripTrailingZeros().toPlainString() + "% tax";
            }
            Pick what = new Pick("", options);
            JTextField many = input("1", 4);
            Sheet s = new Sheet(desk, "Add a charge", "Booking #" + id, 460);
            s.put(field("What for?", what), field("How many?", many));
            s.onSave("Add to bill", false, () -> {
                if (what.value().isEmpty()) throw new Mistake("Choose a service.");
                s.send(operation("charge", pairs("bookingId", id, "serviceId", what.value(), "quantity", "" + count(many, 1, 1000, "Enter a number from 1 to 1000."))), d -> saved("Charge added.", ""));
            });
            s.open();
        });
    }

    private void discount(JsonObject bill) {
        String id = folio;
        BigDecimal most = number(bill, "subtotal");
        JTextField sum = input(number(bill, "discount").toPlainString(), 13), why = input("", 240);
        Sheet s = new Sheet(desk, "Discount", val(bill, "guest") + ", booking #" + id, 460);
        s.put(field("Discount on the whole bill (₹)", sum), para("This replaces any discount already given. Enter 0 to remove it."), field("Reason", why));
        say("");
        s.onSave("Continue", false, () -> {
            String amount = amount(sum, "0", most.toPlainString(), "Enter an amount from 0 to " + rupees(most) + ".").toPlainString(), reason = needed(why, "Write the reason.");
            s.dispose();
            Sheet.ask(desk, "Apply this discount?", rupees(amount) + " off the bill of " + val(bill, "guest") + ".", "Apply discount", false, operation("discount", pairs("bookingId", id, "amount", amount, "reason", reason)), d -> saved("The discount is changed.", ""));
        });
        s.open();
    }

    private void refund(JsonObject payment) {
        BigDecimal left = number(payment, "amount").subtract(number(payment, "refunded"));
        JTextField sum = input("", 13), why = input("", 240);
        Sheet s = new Sheet(desk, "Record a refund", "Receipt #" + val(payment, "payment_id") + ", " + rupees(val(payment, "amount")) + " by " + method(val(payment, "payment_method")), 460);
        s.put(field("Amount given back (₹)", sum), para("Up to " + rupees(left) + " of this payment can be given back."), field("Reason", why));
        say("");
        s.onSave("Continue", false, () -> {
            String amount = amount(sum, "0.01", left.toPlainString(), "Enter an amount up to " + rupees(left) + ".").toPlainString(), reason = needed(why, "Write the reason.");
            s.dispose();
            Sheet.ask(desk, "Record this refund?", rupees(amount) + " goes back to the guest. It can't be undone." + (desk.isDemo() ? " This is a demo, no real money moves." : ""), "Record refund", true, operation("refund", pairs("paymentId", val(payment, "payment_id"), "amount", amount, "reason", reason)), d -> saved("Refund of " + rupees(amount) + " recorded.", d));
        });
        s.open();
    }

    /* ---- Services ---- */

    private void loadServices() {
        fetch("list", () -> rows("catalog", pairs("limit", "100")), list -> {
            if (tab != SERVICES) return;
            swap(tools, ends(csvLinkFlow(list), main("Add a service", "plus", () -> service(null))));
            tools.setVisible(true);
            JPanel lines = stack(0);
            for (JsonObject s : list) {
                boolean on = val(s, "active").equals("true");
                JPanel line = padded(clear(new Fluid.Cols(14, 2, 1, 1, 130, 0).middle()), 11, 18, 11, 16);
                line.add(stack(0, strong(val(s, "name")), muted(val(s, "category"))));
                line.add(stack(0, muted("Before tax"), strong(rupees(val(s, "price")))));
                line.add(stack(0, muted("Tax"), text(number(s, "tax_pct").stripTrailingZeros().toPlainString() + "%")));
                line.add(clear(new Fluid.Flow(6), new Chip(on ? "In use" : "Not in use", on ? "good" : "plain", null), sample("SERVICE", val(s, "id"))));
                line.add(link("Edit", "pencil", () -> service(s)));
                lines.add(line);
                lines.add(rule("border"));
            }
            body(padded(clear(new BorderLayout(), framed(list.isEmpty() ? empty("receipt", "No services yet.") : lines, null)), 0, 29, 20, 29));
        });
    }

    private JPanel csvLinkFlow(List<JsonObject> list) { return flow(10, csvLink("services", () -> list)); }

    private void service(JsonObject old) {
        boolean fresh = old == null;
        JTextField name = input(fresh ? "" : val(old, "name"), 120), category = input(fresh ? "" : val(old, "category"), 60), price = input(fresh ? "" : val(old, "price"), 13), tax = input(fresh ? "18" : val(old, "tax_pct"), 6);
        JCheckBox on = new JCheckBox("Can be added to bills", fresh || val(old, "active").equals("true"));
        Sheet s = new Sheet(desk, fresh ? "Add a service" : "Edit service", fresh ? null : val(old, "name"), 460);
        s.put(field("Name", name), field("Category", category), clear(new Fluid.Cols(12, 1, 1), field("Price before tax (₹)", price), field("Tax (%)", tax)), on, fresh ? null : note("Charges already on a bill keep the price they were added at.", "info"));
        say("");
        s.onSave(fresh ? "Add service" : "Save changes", false, () -> s.send(operation("service-save", pairs("id", fresh ? "" : val(old, "id"), "name", needed(name, "Enter the service's name."), "category", needed(category, "Enter a category."), "price", amount(price, "0.01", "9999999999.99", "Enter the price before tax.").toPlainString(), "taxPct", amount(tax, "0", "100", "Enter the tax as a number from 0 to 100.").toPlainString(), "active", "" + on.isSelected())), d -> saved(fresh ? "The service is added." : "The service is changed.", "")));
        s.open();
    }
}
