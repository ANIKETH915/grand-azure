package ui.connected;

import api.HotelApi;
import com.google.gson.*;
import javax.swing.*;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Tabbed operational console; business calculations and authorization remain on the server. */
final class AdvancedPanel extends JPanel {
    private final ConnectedWorkspace workspace;

    private final List<JsonObject> views = new ArrayList<>(), rows = new ArrayList<>();
    private final JComboBox<String> tabs = new JComboBox<>();
    private final JPanel filterBar = wrapRow(8, 4), actionBar = wrapRow(8, 4);
    private final JPanel center = new JPanel(new BorderLayout(5, 5));
    private final JLabel hint = new JLabel(""), pageLabel = reservationLabel("");
    private final JButton prev = new JButton("Previous"), next = new JButton("Next"), load = new JButton("Load records");
    private final Map<String, JComponent> inputs = new LinkedHashMap<>();
    private Map<String, String> filters = new LinkedHashMap<>();
    private JsonObject view;
    private int offset, selected = -1, tabIndex;
    private String bookingId = "";
    private final String groupName;
    private final javax.swing.Timer timer;
    private boolean switching;
    AdvancedPanel(ConnectedWorkspace workspace, String group) {
        super(new BorderLayout(8, 8));
        this.workspace = workspace;
        this.groupName = group;
        timer = new javax.swing.Timer(12000, e -> {
            if (isShowing() && !workspace.busy && selected<0) reload();
        });
        try (var in = ConnectedWorkspace.class.getResourceAsStream("/connected/advanced-modules.json")) {
            if (in == null) throw new java.io.IOException("Module configuration missing");
            JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray(group)) {
                JsonObject v = el.getAsJsonObject();
                if (!flag(v, "admin") || workspace.admin()) {
                    views.add(v);
                    tabs.addItem(val(v, "label"));
                }
            }
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Module configuration unavailable", ex);
        }
        if (views.isEmpty()) throw new IllegalStateException("No authorized modules");
        JPanel top = new JPanel(new BorderLayout(4, 6));
        JPanel titleRow = new JPanel(new BorderLayout(6, 0));
        titleRow.add(heading(group, 22), BorderLayout.CENTER);
        titleRow.add(tabs, BorderLayout.EAST);
        top.add(titleRow, BorderLayout.NORTH);
        JPanel descriptions = new JPanel(new BorderLayout());
        descriptions.add(hint, BorderLayout.NORTH);
        descriptions.add(filterBar, BorderLayout.CENTER);
        top.add(descriptions, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout());
        JPanel pager = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        pageLabel.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        pager.add(prev);
        pager.add(pageLabel);
        pager.add(next);
        bottom.add(pager, BorderLayout.NORTH);
        bottom.add(actionBar, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        ConnectedTheme.primary(load);
        tabs.addActionListener(e -> {
            if (switching) return;
            if (workspace.busy) {
                switching = true;
                tabs.setSelectedIndex(tabIndex);
                switching = false;
                return;
            }
            selectTab(tabs.getSelectedIndex());
            reload();
        });
        prev.addActionListener(e -> {
            if (!workspace.busy && offset> 0) {
                offset -= 50;
                reload();
            }
        });
        next.addActionListener(e -> {
            if (!workspace.busy && rows.size() >= 50) {
                offset += 50;
                reload();
            }
        });
        load.addActionListener(e -> workspace.guarded(() -> {
            capture();
            offset = 0;
            reload();
        }));
        if (group.equals("Billing") && !workspace.billingJump.isEmpty()) {
            bookingId = workspace.billingJump;
            workspace.billingJump = "";
            switching = true;
            tabs.setSelectedIndex(1);
            switching = false;
            selectTab(1);
        } else selectTab(0);
    }
    @Override public void addNotify() {
        super.addNotify();
        timer.start();
    }
    @Override public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }
    private boolean flag(JsonObject o, String key) {
        return o.has(key) && o.get(key).getAsBoolean();
    }
    private String def(String s) {
        return switch (s) {
            case "TODAY" -> today().toString();
            case "NEXT_WEEK" -> today().plusDays(7).toString();
            case "MONTH_START" -> today().withDayOfMonth(1).toString();
            case "AUTO_REF" -> "GA-" + java.util.UUID.randomUUID();
            default -> s;
        };
    }
    private List<JsonObject> objects(JsonObject o, String key) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray(key)) out.add(e.getAsJsonObject());
        return out;
    }
    private JComponent input(JsonObject f, String value, List<JsonObject> options) {
        String kind = val(f, "kind");
        if (f.has("choices")) {
            JComboBox<String> box = new JComboBox<>();
            for (JsonElement el : f.getAsJsonArray("choices")) box.addItem(el.getAsString());
            box.setSelectedItem(value);
            return box;
        }
        if (java.util.Set.of("room", "guest", "service", "booking").contains(kind) && options != null) {
            JComboBox<String> box = new JComboBox<>();
            box.setEditable(true);
            box.addItem("");
            for (JsonObject item : options) {
                String id = switch (kind) {
                    case "room" -> val(item, "roomId");
                    case "guest" -> val(item, "customerId");
                    case "service" -> val(item, "id");
                    default -> val(item, "booking_id");
                };
                String label = switch (kind) {
                    case "room" -> val(item, "roomNumber");
                    case "guest" -> val(item, "fullName");
                    case "service" -> val(item, "name");
                    default -> val(item, "guest") + " / Room " + val(item, "room_number");
                };
                box.addItem(id + " | " + label);
            }
            box.setSelectedItem(value);
            box.setPreferredSize(new Dimension(260, 32));
            return box;
        }
        JTextField field = new JTextField(value, kind.equals("date") ? 11 : 12);
        return field;
    }
    private String readInput(JComponent c) {
        if (c instanceof JTextField f) return f.getText().strip();
        if (c instanceof JComboBox< ? > combo) {
            Object o = combo.isEditable() ? combo.getEditor().getItem() : combo.getSelectedItem();
            String v = o == null ? "" : o.toString();
            return v.contains(" | ") ? v.substring(0, v.indexOf(" | ")).strip() : v;
        }
        return "";
    }
    private String labelKey(String s) {
        String k = s.replace('_', ' ');
        return k.isEmpty() ? k : Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }
    private void selectTab(int i) {
        tabIndex = i;
        view = views.get(i);
        offset = 0;
        selected = -1;
        rows.clear();
        filters = new LinkedHashMap<>();
        inputs.clear();
        filterBar.removeAll();
        String desc = val(view, "description");
        if (workspace.isDemo() && "Billing".equals(groupName)) {
            desc = desc + " Demo Mode: Payments recorded here are simulated; no real charges are processed.";
        }
        hint.setText("<html><body style='width:560px'>" + escapeHtml(desc) + "</body></html>");
        hint.setToolTipText(desc);
        for (JsonObject f : objects(view, "fields")) {
            String k = val(f, "key"), value = k.equals("bookingId") ? bookingId : def(val(f, "default"));
            JComponent c = input(f, value, null);
            inputs.put(k, c);
            JPanel item = new JPanel(new BorderLayout(0, 3));
            JLabel caption = reservationLabel(val(f, "label") + (val(f, "kind").equals("date") ? " (YYYY-MM-DD)" : ""));
            caption.setLabelFor(c);
            item.add(caption, BorderLayout.NORTH);
            item.add(c, BorderLayout.CENTER);
            filterBar.add(item);
        }
        filterBar.add(load);
        capture();
        render();
        filterBar.revalidate();
        filterBar.repaint();
    }
    private void capture() {
        filters = new LinkedHashMap<>();
        inputs.forEach((k, c) -> filters.put(k, readInput(c)));
        if (filters.containsKey("bookingId")) bookingId = filters.get("bookingId");
    }
    void reload() {
        if (workspace.busy) return;
        if (filters.containsKey("bookingId") && !filters.get("bookingId").matches("[1-9][0-9]*")) {
            rows.clear();
            selected = -1;
            render();
            pageLabel.setText("Select a reservation ID from Guest folios");
            return;
        }
        JsonObject expected = view;
        Map<String, String> params = new LinkedHashMap<>(filters);
        for (var entry : view.getAsJsonObject("fixed").entrySet()) params.put(entry.getKey(), entry.getValue().getAsString());
        params.put("limit", "50");
        params.put("offset", Integer.toString(offset));
        workspace.work(() -> workspace.api.operationsRead(val(expected, "key"), params), result -> {
            if (view != expected || !isShowing()) return;
            rows.clear();
            for (JsonElement el : result) rows.add(el.getAsJsonObject());
            selected = -1;
            render();
        }, false, () -> {});
    }
    private boolean hasSelection() {
        return selected >= 0 && selected<rows.size();
    }
    private void choose(int i) {
        selected = i;
        for (Component c : actionBar.getComponents()) if (c instanceof JButton b && Boolean.TRUE.equals(b.getClientProperty("selection"))) b.setEnabled(hasSelection());
    }
    private Object display(JsonObject o, String key) {
        String value = val(o, key);
        if (value.isEmpty()) return "—";
        if (java.util.Set.of("price", "recommended", "stay_total", "total_amount", "total", "room_amount", "subtotal", "discount", "tax", "received", "refunded", "due", "amount", "invoice_total", "collections", "refunds", "net_collections", "collected", "counted", "gross", "min_rate", "max_rate", "open_folio_balance", "room_rate_per_stay_night").contains(key)) return money(value);
        if (value.matches("\\d{4}-\\d{2}-\\d{2}")) return displayDate(value);
        return value;
    }
    private void render() {
        center.removeAll();
        actionBar.removeAll();
        String mode = val(view, "mode");
        if (rows.isEmpty()) center.add(safeLabel("No loaded records. Use Load records / Refresh."), BorderLayout.NORTH);
        else if (mode.equals("floor")) {
            JPanel grid = new JPanel(new GridLayout(0, 4, 8, 8));
            for (int i = 0; i<rows.size(); i++) {
                JsonObject r = rows.get(i);
                int index = i;
                boolean isSampleRoom = workspace.isSample("ROOM", val(r, "room_id"));
                JButton tile = new JButton("<html><b>Room " + escapeHtml(val(r, "room_number")) + (isSampleRoom ? " · Sample" : "") + "</b><br>" + escapeHtml(val(r, "room_type")) + "<br>" + escapeHtml(val(r, "status")) + "</html>");
                if (isSampleRoom) tile.setToolTipText(workspace.sampleLabel());
                tile.setPreferredSize(new Dimension(145, 92));
                tile.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 5, 0, 0, switch (val(r, "status")) {
                    case "AVAILABLE" -> new Color(0x059669);
                    case "MAINTENANCE" -> new Color(0xDC2626);
                    default -> new Color(0xD97706);
                }), BorderFactory.createEmptyBorder(8, 8, 8, 8)));
                tile.addActionListener(e -> {
                    choose(index);
                    for (Component child : grid.getComponents()) if (child instanceof JButton b) b.setSelected(b == tile);
                    pageLabel.setText("Selected room " + val(r, "room_number"));
                });
                grid.add(tile);
            }
            JPanel floor = new JPanel(new BorderLayout());
            floor.add(grid, BorderLayout.NORTH);
            center.add(new JScrollPane(floor));
        }
        else if (mode.equals("calendar")) {
            List<String> days = new ArrayList<>();
            try {
                for (LocalDate d = LocalDate.parse(filters.get("from")); d.isBefore(LocalDate.parse(filters.get("to"))) && days.size()<31; d = d.plusDays(1)) days.add(d.toString());
            } catch (Exception ignored) {}
            List<String> columns = new ArrayList<>(List.of("Room / reservation", "Guest"));
            columns.addAll(days.stream().map(d -> displayDate(d).substring(0, 5)).toList());
            boolean demoCalendar = workspace.isDemo();
            if (demoCalendar) columns.add("Record note");
            DefaultTableModel m = readOnly(columns.toArray(String[]::new));
            for (JsonObject r : rows) {
                List<Object> line = new ArrayList<>(List.of(val(r, "room_number") + " / #" + val(r, "booking_id"), val(r, "guest")));
                for (String d : days) line.add(d.compareTo(val(r, "check_in")) >= 0 && d.compareTo(val(r, "check_out"))<0 ? "●" : "");
                if (demoCalendar) line.add(workspace.isSample("BOOKING", val(r, "booking_id")) ? workspace.sampleLabel() : "");
                m.addRow(line.toArray());
            }
            JTable t = table(m);
            t.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable tab, Object value, boolean sel, boolean focus, int r, int c) {
                    putClientProperty("html.disable", Boolean.TRUE);
                    Component comp = super.getTableCellRendererComponent(tab, value, sel, focus, r, c);
                    if (!sel && c >= 2 && "●".equals(value)) {
                        comp.setBackground(new Color(workspace.dark ? 0x14532D : 0xD1FAE5));
                        comp.setForeground(new Color(workspace.dark ? 0xA7F3D0 : 0x047857));
                    }
                    return comp;
                }
            });
            for (int i = 0; i<t.getColumnCount(); i++) t.getColumnModel().getColumn(i).setPreferredWidth(demoCalendar && i == t.getColumnCount() - 1 ? 260 : (i<2 ? 165 : 65));
            center.add(recordScroll(t));
        }
        else if (mode.equals("bill") || mode.equals("summary")) {
            JsonObject r = rows.get(0);
            String viewKey = val(view, "key");
            boolean isIssued = "ISSUED".equals(val(r, "status"));
            boolean isSampleBill = "bill".equals(viewKey) && workspace.isDemo() && (isIssued
                    ? workspace.isSample("INVOICE", val(r, "invoice_id"))
                    : (workspace.isSample("FOLIO", val(r, "booking_id")) || workspace.isSample("BOOKING", val(r, "booking_id"))));
            JPanel summary = new JPanel(new GridLayout(0, 4, 8, 8));
            for (var entry : r.entrySet()) if (!entry.getKey().equals("snapshot")) {
                JPanel cell = new JPanel(new BorderLayout(4, 4));
                cell.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
                cell.add(safeLabel(labelKey(entry.getKey())), BorderLayout.NORTH);
                cell.add(heading(String.valueOf(display(r, entry.getKey())), 15), BorderLayout.CENTER);
                summary.add(cell);
            }
            JScrollPane summaryScroll = new JScrollPane(summary, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
            summaryScroll.setPreferredSize(new Dimension(650, Math.min(216, summary.getPreferredSize().height + 6)));
            summaryScroll.setBorder(null);
            if (isSampleBill) {
                JPanel northWrap = new JPanel(new BorderLayout(0, 6));
                JLabel sampleNotice = safeLabel("Record note: " + workspace.sampleLabel());
                sampleNotice.setForeground(ConnectedTheme.tone("warning"));
                sampleNotice.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
                northWrap.add(sampleNotice, BorderLayout.NORTH);
                northWrap.add(summaryScroll, BorderLayout.CENTER);
                center.add(northWrap, BorderLayout.NORTH);
            } else {
                center.add(summaryScroll, BorderLayout.NORTH);
            }
            if (r.has("snapshot")) {
                JTextArea text = new JTextArea(val(r, "snapshot"));
                text.setEditable(false);
                text.setLineWrap(true);
                text.setWrapStyleWord(true);
                text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
                center.add(new JScrollPane(text), BorderLayout.CENTER);
            } else if (mode.equals("bill")) addTable(rows.subList(1, rows.size()), List.of("description", "gross", "discount", "tax_pct", "tax", "total"), false);
            else {
                List<String> cols = new ArrayList<>();
                for (JsonObject row : rows.subList(1, rows.size())) for (var entry : row.entrySet()) if (!cols.contains(entry.getKey())) cols.add(entry.getKey());
                addTable(rows.subList(1, rows.size()), cols, false);
            }
        }
        else {
            List<String> cols = new ArrayList<>();
            for (JsonElement el : view.getAsJsonArray("columns")) cols.add(el.getAsString());
            if (cols.isEmpty()) for (JsonObject r : rows) for (var entry : r.entrySet()) if (!cols.contains(entry.getKey()) && !entry.getKey().equals("snapshot")) cols.add(entry.getKey());
            addTable(rows, cols, true);
        }
        boolean paged = flag(view, "paged");
        prev.setVisible(paged);
        next.setVisible(paged);
        prev.setEnabled(offset> 0);
        next.setEnabled(rows.size() >= 50 && offset<100000);
        pageLabel.setText(paged ? "Page " + (offset / 50 + 1) + " · " + rows.size() + " records" : rows.size() + " records");
        for (JsonObject a : objects(view, "actions")) {
            if (flag(a, "admin") && !workspace.admin()) continue;
            JButton b = new JButton(val(a, "label"));
            b.putClientProperty("selection", flag(a, "selected"));
            b.setEnabled(!flag(a, "selected"));
            b.addActionListener(e -> workspace.guarded(() -> begin(a)));
            actionBar.add(b);
        }
        revalidate();
        repaint();
    }
    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
    private DefaultTableModel readOnly(String[] cols) {
        return new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
    }
    private JTable table(DefaultTableModel m) {
        JTable t = new RecordTable(m, () -> "No records in this view") {
            @Override public String getToolTipText(java.awt.event.MouseEvent e) {
                int row = rowAtPoint(e.getPoint()), col = columnAtPoint(e.getPoint());
                if (row<0 || col<0) return null;
                Object value = getValueAt(row, col);
                return value == null ? null : "Value: " + value;
            }
        };
        t.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tab, Object value, boolean sel, boolean focus, int r, int c) {
                putClientProperty("html.disable", Boolean.TRUE);
                Component component = super.getTableCellRendererComponent(tab, value, sel, focus, r, c);
                cellPadding(this, tab, sel, focus, r);
                int mc = tab.convertColumnIndexToModel(c);
                if (!sel && "Record note".equals(tab.getModel().getColumnName(mc)) && value != null && !value.toString().isEmpty()) {
                    setForeground(ConnectedTheme.tone("warning"));
                }
                return component;
            }
        });
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setAutoCreateRowSorter(true);
        return t;
    }
    private String rowSampleNote(JsonObject r) {
        if (!workspace.isDemo() || view == null) return "";
        String key = val(view, "key");
        boolean hit = switch (key) {
            case "folios" -> workspace.isSample("FOLIO", val(r, "booking_id"))
                    || workspace.isSample("BOOKING", val(r, "booking_id"))
                    || workspace.isSample("INVOICE", val(r, "invoice_id"));
            case "payments" -> workspace.isSample("PAYMENT", val(r, "payment_id"));
            case "catalog" -> workspace.isSample("SERVICE", val(r, "id"));
            case "allocation", "pricing" -> workspace.isSample("ROOM", val(r, "room_id"));
            default -> false;
        };
        return hit ? workspace.sampleLabel() : "";
    }

    private void addTable(List<JsonObject> data, List<String> cols, boolean choose) {
        String viewKey = view == null ? "" : val(view, "key");
        boolean showSampleCol = choose && workspace.isDemo() && java.util.Set.of("folios", "payments", "catalog", "allocation", "pricing").contains(viewKey);
        List<String> headers = new ArrayList<>(cols.stream().map(this::labelKey).toList());
        if (showSampleCol) headers.add("Record note");
        DefaultTableModel m = readOnly(headers.toArray(String[]::new));
        for (JsonObject r : data) {
            List<Object> rowCells = new ArrayList<>(cols.stream().map(k -> display(r, k)).toList());
            if (showSampleCol) rowCells.add(rowSampleNote(r));
            m.addRow(rowCells.toArray());
        }
        JTable t = table(m);
        for (int i = 0; i<headers.size(); i++) {
            var column = t.getColumnModel().getColumn(i);
            int width;
            if (i >= cols.size()) {
                width = 265;
            } else {
                String key = cols.get(i);
                width = key.contains("description") || key.contains("name") || key.equals("guest") || key.equals("setting_value") ? 220 : 130;
            }
            var headerRenderer = t.getTableHeader().getDefaultRenderer();
            width = Math.max(width, headerRenderer.getTableCellRendererComponent(t, column.getHeaderValue(), false, false, -1, i).getPreferredSize().width + 26);
            for (int r = 0; r<t.getRowCount(); r++) width = Math.max(width, t.prepareRenderer(t.getCellRenderer(r, i), r, i).getPreferredSize().width + 24);
            column.setPreferredWidth(Math.min(460, width));
        }
        if (choose) t.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) choose(t.getSelectedRow()<0 ? -1 : t.convertRowIndexToModel(t.getSelectedRow()));
        });
        center.add(recordScroll(t), BorderLayout.CENTER);
    }
    private static final java.util.regex.Pattern CSV_FORMULA = java.util.regex.Pattern.compile("^[\\s\\t\\r]*[=+@-]|^[\\t\\r|]", java.util.regex.Pattern.DOTALL);

    private String csvCell(JsonElement el) {
        String value = el == null || el.isJsonNull() ? "" : el.getAsString();
        if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() && CSV_FORMULA.matcher(value).find()) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
    private void exportCsv() {
        List<String> cols = new ArrayList<>();
        for (JsonObject r : rows) for (var en : r.entrySet()) if (!cols.contains(en.getKey()) && !en.getKey().equals("snapshot")) cols.add(en.getKey());
        StringBuilder out = new StringBuilder("\uFEFF");
        out.append(String.join(",", cols)).append("\r\n");
        for (JsonObject r : rows) {
            List<String> cells = new ArrayList<>();
            for (String c : cols) cells.add(csvCell(r.get(c)));
            out.append(String.join(",", cells)).append("\r\n");
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("GrandAzure-" + val(view, "key") + ".csv"));
        if (chooser.showSaveDialog(workspace) != JFileChooser.APPROVE_OPTION) return;
        java.io.File file = chooser.getSelectedFile();
        if (file.exists() && !workspace.confirm("Replace existing CSV?")) return;
        String content = out.toString();
        workspace.work(() -> {
            java.nio.file.Files.writeString(file.toPath(), content, java.nio.charset.StandardCharsets.UTF_8);
            return file;
        }, saved -> workspace.status.setText("Loaded report exported."), false, () -> {});
    }
    private void begin(JsonObject a) {
        if (workspace.busy || flag(a, "selected") && !hasSelection()) return;
        String key = val(a, "key");
        if (key.equals("export-csv")) {
            exportCsv();
            return;
        }
        JsonObject record = hasSelection() ? rows.get(selected) : new JsonObject();
        if (key.equals("view-bill") || key.equals("view-payments")) {
            bookingId = val(record, "booking_id");
            for (int i = 0; i<views.size(); i++) if (val(views.get(i), "key").equals(key.equals("view-bill") ? "bill" : "payments")) {
                tabs.setSelectedIndex(i);
                return;
            }
        }
        if (key.equals("pdf")) {
            String rawId = inputs.get("bookingId") instanceof JTextField tf ? tf.getText().strip() : filters.getOrDefault("bookingId", "0");
            long id;
            try {
                id = Long.parseLong(rawId);
                if (id <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                workspace.status.setText("Enter a valid numeric reservation ID before downloading PDF.");
                return;
            }
            JFileChooser chooser = new JFileChooser();
            chooser.setSelectedFile(new java.io.File("GrandAzure-Invoice-" + id + ".pdf"));
            if (chooser.showSaveDialog(workspace) != JFileChooser.APPROVE_OPTION) return;
            java.io.File file = chooser.getSelectedFile();
            if (file.exists() && !workspace.confirm("Replace existing PDF?")) return;
            workspace.work(() -> {
                byte[] data = workspace.api.invoicePdf(id);
                java.nio.file.Files.write(file.toPath(), data);
                return file;
            }, saved -> {
                if (java.awt.Desktop.isDesktopSupported() && workspace.confirm("PDF saved. Open for printing?")) {
                    try {
                        java.awt.Desktop.getDesktop().open(saved);
                    } catch (java.io.IOException ex) {
                        workspace.status.setText("PDF saved; open it manually.");
                    }
                }
            }, true, () -> {});
            return;
        }
        var fields = objects(a, "fields");
        if (fields.stream().anyMatch(f -> java.util.Set.of("room", "guest", "service").contains(val(f, "kind")))) {
            workspace.work(() -> {
                Map<String, List<JsonObject>> opts = new LinkedHashMap<>();
                for (JsonObject f : fields) {
                    String kind = val(f, "kind");
                    if (opts.containsKey(kind)) continue;
                    List<JsonObject> list = switch (kind) {
                        case "room" -> workspace.collect(workspace.api::rooms);
                        case "guest" -> workspace.collect(workspace.api::guests);
                        case "service" -> {
                            List<JsonObject> x = new ArrayList<>();
                            for (JsonElement e : workspace.api.operationsRead("catalog", Map.of("limit", "100"))) if (flag(e.getAsJsonObject(), "active")) x.add(e.getAsJsonObject());
                            yield x;
                        }
                        default -> null;
                    };
                    if (list != null) opts.put(kind, list);
                }
                return opts;
            }, opts -> dialog(a, record, opts), false, () -> {});
        } else dialog(a, record, Map.of());
    }
    private void dialog(JsonObject a, JsonObject record, Map<String, List<JsonObject>> options) {
        if (!isShowing()) return;
        String key = val(a, "key");
        Map<String, String> p = new LinkedHashMap<>();
        for (var entry : view.getAsJsonObject("fixed").entrySet()) p.put(entry.getKey(), entry.getValue().getAsString());
        if (filters.containsKey("bookingId")) p.put("bookingId", filters.get("bookingId"));
        Map<String, String> settings = new LinkedHashMap<>();
        if (val(view, "key").equals("settings")) for (JsonObject r : rows) settings.put(val(r, "setting_key"), val(r, "setting_value"));
        List<JsonObject> fields = objects(a, "fields");
        String[] labels = new String[fields.size()];
        JComponent[] controls = new JComponent[fields.size()];
        for (int i = 0; i<fields.size(); i++) {
            JsonObject f = fields.get(i);
            String row = val(f, "row"), value = def(val(f, "default"));
            if (!row.isEmpty()) {
                if (settings.containsKey(row)) value = settings.get(row);
                else if (record.has(row) && !record.get(row).isJsonNull()) value = val(record, row);
            }
            labels[i] = val(f, "label") + (val(f, "kind").equals("date") ? " (YYYY-MM-DD)" : "");
            controls[i] = input(f, value, options.get(val(f, "kind")));
        }
        if (fields.size()> 0 && !workspace.form(val(a, "label"), labels, controls)) return;
        for (int i = 0; i<fields.size(); i++) p.put(val(fields.get(i), "key"), readInput(controls[i]));
        if (flag(a, "confirm")) {
            String confirmText = workspace.isDemo() && ("payment".equals(key) || "refund".equals(key))
                    ? val(a, "label") + "? Confirm simulated demo transaction (no real charge occurs)."
                    : val(a, "label") + "? Confirm actual hotel transaction or change.";
            if (!workspace.confirm(confirmText)) return;
        }
        p.put("requestId", java.util.UUID.randomUUID().toString());
        Map<String, String> currentFilters = new LinkedHashMap<>(filters);
        final HotelApi.BookingInput allocInput;
        if (key.equals("allocate")) {
            try {
                long roomId = Long.parseLong(val(record, "room_id"));
                long custId = Long.parseLong(p.getOrDefault("customerId", "").strip());
                int guests = Integer.parseInt(currentFilters.getOrDefault("guests", "").strip());
                if (roomId <= 0 || custId <= 0 || guests < 1 || guests > 20) throw new IllegalArgumentException();
                allocInput = new HotelApi.BookingInput(roomId, custId, currentFilters.get("from"), currentFilters.get("to"), guests);
            } catch (RuntimeException ex) {
                workspace.status.setText("Select a valid guest, dates, and guest count before creating a reservation.");
                return;
            }
        } else {
            allocInput = null;
        }
        workspace.work(() -> {
            if (allocInput != null) workspace.api.createBooking(allocInput);
            else workspace.api.operationsWrite(key, p);
            return null;
        }, ignored -> {
            selected = -1;
            reload();
        }, true, () -> {});
    }
}
