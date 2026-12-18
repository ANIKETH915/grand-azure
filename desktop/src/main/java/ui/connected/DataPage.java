package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Shared paged, searchable and selectable record table. */
final class DataPage extends JPanel {
    private final ConnectedWorkspace workspace;

    final DefaultTableModel model;
    final JTable table;
    final JPanel buttons = wrapRow(8, 4);
    final JPanel searchRow = wrapRow(8, 4);
    final List<JsonObject> rawRows = new ArrayList<>();
    Runnable onSelection = () -> {};
    final JLabel page = safeLabel("Refresh to load records");
    private final JButton previous = new JButton("Previous"), next = new JButton("Next"), reload = new JButton("Refresh");
    private java.util.function.BooleanSupplier pagingAllowed = () -> true;
    private String unloadedText = "Refresh to load records";
    final String[] keys;
    final Loader loader;
    private final String sampleEntityType;
    private final boolean showSampleColumn;
    Predicate<JsonObject> filter = row -> true;
    final JTextField search = new JTextField(15);
    int offset, count;
    boolean loaded;

    DataPage(ConnectedWorkspace workspace, String[] keys, String[] columns, Loader loader) {
        this(workspace, keys, columns, loader, null);
    }

    DataPage(ConnectedWorkspace workspace, String[] keys, String[] columns, Loader loader, String sampleEntityType) {
        super(new BorderLayout(8, 8));
        this.workspace = workspace;
        this.keys = keys;
        this.loader = loader;
        this.sampleEntityType = sampleEntityType;
        this.showSampleColumn = sampleEntityType != null && workspace.isDemo();
        String[] tableColumns = columns;
        if (this.showSampleColumn) {
            tableColumns = java.util.Arrays.copyOf(columns, columns.length + 1);
            tableColumns[columns.length] = "Record note";
        }
        model = new DefaultTableModel(tableColumns, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        table = new RecordTable(model, () -> !loaded ? "No records loaded" : "No matching records on this page");
        table.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
                putClientProperty("html.disable", Boolean.TRUE);
                int modelCol = t.convertColumnIndexToModel(col);
                String text = value == null ? "" : String.valueOf(value);
                if (modelCol >= keys.length) {
                    Component c = super.getTableCellRendererComponent(t, text, selected, focus, row, col);
                    cellPadding(this, t, selected, focus, row);
                    setHorizontalAlignment(LEFT);
                    setToolTipText(text.isEmpty() ? null : text);
                    if (!selected && !text.isEmpty()) setForeground(ConnectedTheme.tone("warning"));
                    return c;
                }
                String key = keys[modelCol];
                if (key.equals("checkIn") || key.equals("checkOut")) text = displayDate(text);
                if (key.equals("occurredAt") || key.equals("createdAt")) text = displayTimestamp(text);
                if (key.equals("active")) text = text.equals("true") ? "Active" : "Inactive";
                if (key.equals("mustChangePassword")) text = text.equals("true") ? "Required" : "Complete";
                if (java.util.Set.of("price", "nightlyRate", "totalAmount").contains(key)) text = money(text);
                Component c = super.getTableCellRendererComponent(t, text, selected, focus, row, col);
                cellPadding(this, t, selected, focus, row);
                setHorizontalAlignment(java.util.Set.of("price", "nightlyRate", "totalAmount", "guestCount", "capacity", "floor").contains(key) ? RIGHT : LEFT);
                if (!selected && (key.equals("status") || key.equals("bookingStatus"))) {
                    setForeground(switch (text) {
                        case "AVAILABLE", "CONFIRMED", "CHECKED_OUT" -> ConnectedTheme.tone("success");
                        case "OCCUPIED", "CHECKED_IN", "CLEANING" -> ConnectedTheme.tone("warning");
                        case "MAINTENANCE", "CANCELLED" -> ConnectedTheme.tone("danger");
                        default -> UIManager.getColor("Table.foreground");
                    });
                }
                return c;
            }
        });
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        for (int i = 0; i<tableColumns.length; i++) {
            var column = table.getColumnModel().getColumn(i);
            int width = i >= keys.length ? 265 : switch (keys[i]) {
                case "fullName", "email", "guestLabel", "address", "action", "occurredAt", "createdAt" -> 210;
                case "username" -> 170;
                case "roomType" -> 190;
                case "status", "bookingStatus", "roomLabel" -> 165;
                case "bookingId", "customerId", "roomId", "staffId", "floor", "guestCount", "capacity" -> 90;
                default -> 110;
            };
            width = Math.max(width, table.getFontMetrics(table.getFont()).stringWidth(tableColumns[i]) + 38);
            column.setPreferredWidth(width);
            column.setWidth(width);
        }
        javax.swing.table.TableRowSorter< ? > sorter = (javax.swing.table.TableRowSorter< ? >) table.getRowSorter();
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void update() {
                String q = search.getText().strip();
                sorter.setRowFilter(q.isEmpty() ? null : RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q)));
                updatePageLabel();
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                update();
            }
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                update();
            }
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                update();
            }
        });
        add(recordScroll(table), BorderLayout.CENTER);
        JPanel toolbar = new JPanel(new BorderLayout(0, 4));
        JLabel searchCaption = safeLabel("Search loaded page");
        searchCaption.setLabelFor(search);
        searchRow.add(searchCaption);
        search.putClientProperty("JTextField.placeholderText", "Search records...");
        searchRow.add(search);
        searchRow.add(reload);
        toolbar.add(searchRow, BorderLayout.NORTH);
        toolbar.add(buttons, BorderLayout.SOUTH);
        add(toolbar, BorderLayout.NORTH);
        JPanel footer = wrapRow(10, 4);
        footer.add(previous);
        footer.add(next);
        footer.add(page);
        add(footer, BorderLayout.SOUTH);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) onSelection.run();
        });
        reload.addActionListener(e -> workspace.guarded(() -> load(offset)));
        previous.addActionListener(e -> workspace.guarded(() -> {
            if (loaded && offset > 0 && pagingAllowed.getAsBoolean()) load(Math.max(0, offset - 50));
        }));
        next.addActionListener(e -> workspace.guarded(() -> {
            if (loaded && count == 50 && offset < 100000 && pagingAllowed.getAsBoolean()) load(offset + 50);
        }));
        updatePager();
    }
    void configureAvailabilityPaging(java.util.function.BooleanSupplier allowed) {
        pagingAllowed = allowed;
        reload.setVisible(false);
        unloadedText = "Search dates to load available rooms";
        page.setText(unloadedText);
        updatePager();
    }
    void updatePager() {
        boolean canPage = loaded && pagingAllowed.getAsBoolean();
        previous.setEnabled(canPage && offset > 0);
        next.setEnabled(canPage && count == 50 && offset < 100000);
    }
    void updatePageLabel() {
        if (loaded) page.setText("Page " + (offset / 50 + 1) + " · " + table.getRowCount() +
                " matching of " + count + " loaded (filters on this page)");
        updatePager();
    }
    JButton button(String label, Runnable command) {
        JButton b = new JButton(label);
        if (java.util.Set.of("Add guest", "Add room", "Create staff", "New reservation", "Walk-in / new reservation").contains(label))
            ConnectedTheme.primary(b);
        b.addActionListener(e -> workspace.guarded(command));
        buttons.add(b);
        return b;
    }
    void renderRows() {
        model.setRowCount(0);
        for (JsonObject row : rawRows) {
            if (!filter.test(row)) continue;
            Object[] cells = new Object[keys.length + (showSampleColumn ? 1 : 0)];
            for (int i = 0; i<keys.length; i++) cells[i] = val(row, keys[i]);
            if (showSampleColumn) {
                cells[keys.length] = workspace.isSample(sampleEntityType, val(row, keys[0])) ? workspace.sampleLabel() : "";
            }
            model.addRow(cells);
        }
        updatePageLabel();
        onSelection.run();
    }
    void load(int target) {
        if (workspace.busy) return;
        workspace.invalidate(this);
        page.setText("Loading...");
        workspace.work(() -> loader.load(target), rows -> {
            for (JsonElement e : rows) rawRows.add(e.getAsJsonObject());
            offset = target;
            count = rows.size();
            loaded = true;
            renderRows();
        }, false, () -> {
            page.setText(unloadedText);
        });
    }
    long selectedId() {
        return Long.parseLong(value(0));
    }
    JsonObject record() {
        String id = value(0);
        for (JsonObject o : rawRows) if (val(o, keys[0]).equals(id)) return o;
        throw new IllegalArgumentException();
    }
    String value(int col) {
        int row = table.getSelectedRow();
        if (row<0 || !loaded) throw new IllegalArgumentException();
        return String.valueOf(model.getValueAt(table.convertRowIndexToModel(row), col));
    }
}
