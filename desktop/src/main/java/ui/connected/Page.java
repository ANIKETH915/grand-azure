package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.*;
import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.*;

/** One place in the hotel system: a heading, what is asked of the server, and what is on screen while it answers. */
abstract class Page extends JPanel {
    static final int ROWS = 50;

    final ConnectedWorkspace desk;
    final Fluid.Column head = padded(new Fluid.Column(12), 20, 29, 12, 29);
    private final JPanel messages = stack(8);
    private final Map<String, Integer> asked = new HashMap<>();
    private final Set<String> failed = new HashSet<>();
    private String said = "", problem = "";

    Page(ConnectedWorkspace desk) {
        super(new BorderLayout());
        this.desk = desk;
        setOpaque(false);
        setFocusable(true);
        messages.setVisible(false);
        add(head, BorderLayout.NORTH);
    }

    /** Asks the server for everything on this page again. */
    abstract void refresh();

    /** Set by the top search box and by links from other pages. */
    void show(String what) {}

    boolean failed() { return !failed.isEmpty(); }

    JPanel messages() { return messages; }

    /* ---- Asking and changing ---- */

    /** Reads in the background. Only the newest answer to each question counts, and only while this page is on screen. */
    <T> void fetch(String what, Callable<T> question, Consumer<T> answer) {
        int ticket = asked.merge(what, 1, Integer::sum);
        desk.read(question, result -> {
            if (asked.get(what) != ticket || !desk.showing(this)) return;
            if (failed.remove(what) && failed.isEmpty()) { problem = ""; drawMessages(); }
            answer.accept(result);
        }, message -> {
            if (asked.get(what) != ticket || !desk.showing(this)) return;
            failed.add(what);
            problem = message;
            drawMessages();
            onFailure(what);
        });
    }

    /** Lets a page replace its waiting bars when nothing could be loaded. */
    void onFailure(String what) {}

    void say(String message) {
        said = message;
        drawMessages();
        if (!message.isEmpty()) desk.announce(message);
    }

    private void drawMessages() {
        messages.removeAll();
        if (!said.isEmpty()) messages.add(banner(said, "good", "circle-check", null));
        if (!problem.isEmpty()) messages.add(banner(problem, "bad", "circle-alert", outline("Try again", "refresh-cw", () -> { say(""); refresh(); })));
        messages.setVisible(messages.getComponentCount() > 0);
        messages.revalidate();
        messages.repaint();
    }

    static JPanel banner(String text, String tone, String icon, Btn action) {
        Card c = padded(new Card(new Fluid.Cols(11, 0, 1, 0).middle(), tone + "-tint", tone, 7), 9, 14, 9, 12);
        c.add(new JLabel(Icons.of(icon, 18, tone + "-ink")));
        c.add(para(text, sans(BODY), tone + "-ink"));
        if (action != null) c.add(action);
        return c;
    }

    /** Sends an operation the server can recognise if it is repeated, and says when it counts to a later day. */
    Callable<String> operation(String action, Map<String, String> body) {
        Map<String, String> sent = new TreeMap<>(body);
        String id = desk.requestIdFor(action + sent);
        sent.put("requestId", id);
        return () -> desk.api.operationsWrite(action, sent);
    }

    void saved(String message, String businessDate) {
        boolean later = !businessDate.isEmpty() && businessDate.compareTo(today().toString()) > 0;
        say(message + (later ? " Today is already closed, so this counts towards " + displayDate(businessDate) + "." : ""));
        refresh();
    }

    List<JsonObject> rows(String view, Map<String, String> params) throws IOException, InterruptedException { return list(desk.api.operationsRead(view, params)); }

    static List<JsonObject> list(JsonArray a) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonElement e : a) out.add(e.getAsJsonObject());
        return out;
    }

    static Map<String, String> pairs(String... pairs) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) if (pairs[i + 1] != null && !pairs[i + 1].isEmpty()) m.put(pairs[i], pairs[i + 1]);
        return m;
    }

    /** "#12" means exactly booking 12; anything else is looked for in names, phones, rooms and numbers. */
    static Map<String, String> looking(String query) { return query.matches("#\\d{1,18}") ? pairs("bookingId", query.substring(1)) : pairs("q", query); }

    /** One page of bookings with their guest and room names, and how many there are in all. */
    record Slice(List<JsonObject> rows, int total, int offset) {}

    Slice bookings(Map<String, String> filters, int offset) throws IOException, InterruptedException {
        Map<String, String> p = new LinkedHashMap<>(filters);
        int total = (int) whole(rows("folios-count", filters).get(0), "total");
        int from = offset < total ? offset : Math.max(0, (total - 1) / ROWS * ROWS);
        p.put("limit", String.valueOf(ROWS));
        p.put("offset", String.valueOf(from));
        return new Slice(rows("folios", p), total, from);
    }

    static JPanel pager(Slice s, String noun, java.util.function.IntConsumer go) {
        int count = s.rows().size();
        JPanel p = clear(new Fluid.Cols(12, 1, 0).middle(), muted(count == 0 ? "No " + noun : (s.offset() + 1) + "–" + (s.offset() + count) + " of " + s.total() + " " + noun));
        if (s.total() > ROWS) p.add(flow(8,
                enabled(named(small("", "chevron-left", () -> go.accept(s.offset() - ROWS)), "Previous page"), s.offset() > 0),
                strong((s.offset() / ROWS + 1) + " of " + ((s.total() - 1) / ROWS + 1)),
                enabled(named(small("", "chevron-right", () -> go.accept(s.offset() + ROWS)), "Next page"), s.offset() + count < s.total())));
        else p.add(new JLabel());
        return padded(p, 9, 18, 9, 12);
    }

    /* ---- Laying out ---- */

    Btn refreshLink() { return link("Refresh", "refresh-cw", () -> { say(""); refresh(); }); }

    /** The line of tabs with whatever belongs at its right end. */
    static JPanel tabLine(Tabs tabs, Component... end) {
        JPanel line = clear(new Fluid.Cols(14, 1, 0).middle(), tabs, flow(12, end));
        JPanel all = stack(0, line, rule("gold-line"));
        return all;
    }

    /** A list on the left and one record's card on the right; each scrolls on its own. */
    static JPanel split(JComponent list, JComponent card) {
        JPanel p = new JPanel(null) {
            @Override public void doLayout() {
                Insets in = getInsets();
                int w = getWidth() - in.left - in.right, h = getHeight() - in.top - in.bottom, side = Math.max(306, Math.min(376, (int) (w * .325))), gap = w < 760 ? 14 : 24;
                getComponent(0).setBounds(in.left, in.top, w - side - gap, h);
                getComponent(1).setBounds(in.left + w - side, in.top, side, h);
            }
        };
        p.setOpaque(false);
        p.setBorder(pad(0, 29, 20, 24));
        p.add(list);
        Fluid.Column column = padded(new Fluid.Column(0), 0, 0, 0, 5);
        column.add(card);
        p.add(scroll(column));
        return p;
    }

    /** A framed list that scrolls inside its frame, with its page turner below. */
    static JComponent framed(JComponent rows, JComponent foot) {
        Card frame = padded(new Card(new BorderLayout(), "surface", "border", 9), 1, 1, foot == null ? 4 : 1, 1);
        Fluid.Column column = new Fluid.Column(0);
        column.add(rows);
        frame.add(scroll(column), BorderLayout.CENTER);
        if (foot != null) frame.add(stack(0, rule("border"), foot), BorderLayout.SOUTH);
        return frame;
    }

    static JScrollPane open(JComponent... parts) {
        Fluid.Column column = padded(new Fluid.Column(18), 0, 29, 24, 26);
        for (JComponent c : parts) if (c != null) column.add(c);
        return scroll(column);
    }

    void body(JComponent c) {
        Component old = ((BorderLayout) getLayout()).getLayoutComponent(BorderLayout.CENTER);
        Point at = old instanceof JScrollPane s ? s.getViewport().getViewPosition() : null;
        if (old != null) {
            keepKeyboard(old);
            remove(old);
        }
        add(c, BorderLayout.CENTER);
        revalidate();
        repaint();
        if (at != null && at.y > 0 && c instanceof JScrollPane s) SwingUtilities.invokeLater(() -> s.getViewport().setViewPosition(at));
        else SwingUtilities.invokeLater(() -> {
            Row chosen = chosenRow(c);
            if (chosen != null) chosen.scrollRectToVisible(new Rectangle(0, 0, chosen.getWidth(), chosen.getHeight()));
        });
    }

    /** The small mark on records that came with a demo hotel. */
    Component sample(String kind, String id) { return desk.isSample(kind, id) ? new Chip("Sample", "plain", null) : null; }

    /* ---- Files ---- */

    Btn csvLink(String name, java.util.function.Supplier<List<JsonObject>> rows) {
        return small("Download CSV", "download", () -> {
            List<JsonObject> data = rows.get();
            if (data == null || data.isEmpty()) { say("There is nothing to download yet."); return; }
            saveFile(name + "-" + today() + ".csv", csv(data).getBytes(StandardCharsets.UTF_8));
        });
    }

    /** Values that a spreadsheet would run as a formula are written as plain text. */
    static String csv(List<JsonObject> rows) {
        Set<String> columns = new LinkedHashSet<>();
        for (JsonObject r : rows) columns.addAll(r.keySet());
        StringBuilder out = new StringBuilder("\uFEFF");
        out.append(String.join(",", columns)).append("\r\n");
        for (JsonObject r : rows) {
            StringJoiner line = new StringJoiner(",");
            for (String c : columns) {
                String v = val(r, c);
                boolean number = v.matches("-?\\d+(\\.\\d+)?");
                if (!number && v.matches("(?s)^[\\s]*[=+\\-@\\t\\r].*")) v = "'" + v;
                line.add("\"" + v.replace("\"", "\"\"") + "\"");
            }
            out.append(line).append("\r\n");
        }
        return out.toString();
    }

    void saveFile(String name, byte[] bytes) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File(name));
        if (chooser.showSaveDialog(desk) != JFileChooser.APPROVE_OPTION) return;
        java.nio.file.Path file = chooser.getSelectedFile().toPath();
        Runnable write = () -> {
            try {
                Files.write(file, bytes);
                say("Saved " + file.getFileName() + ".");
            } catch (IOException ex) {
                say("");
                JOptionPane.showMessageDialog(desk, "The file could not be saved there. Choose another folder.", "Not saved", JOptionPane.WARNING_MESSAGE);
            }
        };
        if (Files.exists(file)) Sheet.ask(desk, "Replace this file?", file.getFileName() + " is already in that folder.", "Replace", () -> true, write);
        else write.run();
    }
}
