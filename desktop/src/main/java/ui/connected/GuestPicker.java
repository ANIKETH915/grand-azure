package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import java.util.List;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Searchable guest selection dialog. */
final class GuestPicker {
    private final ConnectedWorkspace workspace;

    GuestPicker(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    JsonObject pickGuest(List<JsonObject> guests) {
        if (guests.isEmpty()) {
            JOptionPane.showMessageDialog(workspace, "No guests found. Add a guest in Guest directory first.");
            return null;
        }
        boolean demo = workspace.isDemo();
        DefaultTableModel m = new DefaultTableModel(demo
                ? new String[] { "ID", "Name", "Email", "Phone", "Record note" }
                : new String[] { "ID", "Name", "Email", "Phone" }, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        for (JsonObject g : guests) {
            if (demo) {
                String note = workspace.isSample("GUEST", val(g, "customerId")) ? workspace.sampleLabel() : "";
                m.addRow(new Object[] { val(g, "customerId"), val(g, "fullName"), val(g, "email"), val(g, "phone"), note });
            } else {
                m.addRow(new Object[] { val(g, "customerId"), val(g, "fullName"), val(g, "email"), val(g, "phone") });
            }
        }
        JTable table = new RecordTable(m, () -> "No matching guests");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(45);
        table.getColumnModel().getColumn(1).setPreferredWidth(180);
        table.getColumnModel().getColumn(2).setPreferredWidth(220);
        table.getColumnModel().getColumn(3).setPreferredWidth(140);
        if (demo) table.getColumnModel().getColumn(4).setPreferredWidth(260);
        table.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                putClientProperty("html.disable", Boolean.TRUE);
                Component component = super.getTableCellRendererComponent(t, v, s, f, r, c);
                cellPadding(this, t, s, f, r);
                if (!s && demo && t.convertColumnIndexToModel(c) == 4 && v != null && !v.toString().isEmpty()) {
                    setForeground(ConnectedTheme.tone("warning"));
                }
                return component;
            }
        });
        JTextField search = new JTextField(24);
        javax.swing.table.TableRowSorter< ? > sorter = (javax.swing.table.TableRowSorter< ? >) table.getRowSorter();
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void filter() {
                String q = search.getText().strip();
                sorter.setRowFilter(q.isEmpty() ? null : RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q)));
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                filter();
            }
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                filter();
            }
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                filter();
            }
        });
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        JPanel top = new JPanel(new BorderLayout(6, 6));
        top.add(safeLabel(guests.size() >= SNAPSHOT_LIMIT ? "First 250 guests only. For others, select from Guest directory." : "Search guest name, email or phone."), BorderLayout.NORTH);
        top.add(search, BorderLayout.SOUTH);
        panel.add(top, BorderLayout.NORTH);
        JScrollPane scroll = recordScroll(table);
        scroll.setPreferredSize(new Dimension(650, 270));
        panel.add(scroll, BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(workspace, panel, "Select guest", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
        int row = table.getSelectedRow();
        if (row<0) {
            workspace.status.setText("Select a guest row first.");
            return null;
        }
        return guests.get(table.convertRowIndexToModel(row));
    }
}
