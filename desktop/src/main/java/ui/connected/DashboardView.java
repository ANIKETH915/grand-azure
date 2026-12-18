package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import java.util.List;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Live dashboard loading, summary and failure rendering. */
final class DashboardView {
    private final ConnectedWorkspace workspace;

    DashboardView(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    private record Snapshot(List<JsonObject> rooms, List<JsonObject> stays, boolean partial) {}

    void loadDashboard() {
        workspace.content.removeAll();
        workspace.content.add(heading("Loading current hotel records…", 18), BorderLayout.NORTH);
        workspace.content.revalidate();
        workspace.content.repaint();
        workspace.refreshAction = this::loadDashboard;
        workspace.work(() -> {
            List<JsonObject> r = workspace.collect(workspace.api::rooms), b = workspace.collect(workspace.api::bookings);
            return new Snapshot(r, b, r.size() >= SNAPSHOT_LIMIT || b.size() >= SNAPSHOT_LIMIT);
        }, this::renderDashboard, false, () -> {});
    }

    private void renderDashboard(Snapshot s) {
        workspace.content.removeAll();
        JPanel overview = new DashboardStack();
        overview.setLayout(new BoxLayout(overview, BoxLayout.Y_AXIS));
        JPanel intro = new JPanel(new BorderLayout());
        intro.add(heading("Hotel overview", 24));
        intro.add(safeLabel(today().format(DISPLAY_DATE) + " · IST"), BorderLayout.EAST);
        intro.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        overview.add(intro);
        JLabel scope = muted(s.partial() ? "Limited snapshot: first 250 rooms / bookings; counts are not hotel totals." : "Live backend snapshot · refresh to update");
        scope.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 6));
        scope.setMaximumSize(new Dimension(Integer.MAX_VALUE, scope.getPreferredSize().height));
        overview.add(scope);
        overview.add(Box.createVerticalStrut(12));
        JPanel quick = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        for (String target : new String[] {
            "Guests", "New reservation", "Front desk"
        }) {
            JButton b = new JButton(switch (target) {
                case "Guests" -> "Add / find guest";
                case "New reservation" -> "New reservation";
                default -> "Front desk";
            });
            b.addActionListener(e -> workspace.guarded(() -> workspace.showPage(target)));
            if (target.equals("New reservation")) ConnectedTheme.primary(b);
            quick.add(b);
        }
        quick.setMaximumSize(new Dimension(Integer.MAX_VALUE, 45));
        overview.add(quick);
        overview.add(Box.createVerticalStrut(10));
        long available = count(s.rooms, "status", "AVAILABLE"), occupied = count(s.rooms, "status", "OCCUPIED"), clean = count(s.rooms, "status", "CLEANING"), maintenance = count(s.rooms, "status", "MAINTENANCE");
        LocalDate d = today();
        long arrivals = s.stays.stream().filter(o -> val(o, "bookingStatus").equals("CONFIRMED") && due(o, "checkIn", d)).count(), departures = s.stays.stream().filter(o -> val(o, "bookingStatus").equals("CHECKED_IN") && due(o, "checkOut", d)).count();
        JPanel metrics = new JPanel(new GridLayout(0, 4, 10, 10));
        String[] labels = {
            s.partial() ? "Rooms in snapshot" : "Total rooms", "Available", "Occupied", "Cleaning", "Maintenance", "Arrivals today", "Departures today", "Occupancy"
        };
        String[] values = {
            "" + s.rooms.size(), "" + available, "" + occupied, "" + clean, "" + maintenance, "" + arrivals, "" + departures, s.rooms.isEmpty() ? "—" : Math.round(100.0 * occupied / s.rooms.size()) + "%"
        };
        for (int i = 0; i<labels.length; i++) {
            JPanel tile = new JPanel(new BorderLayout(4, 5));
            tile.setBorder(BorderFactory.createCompoundBorder(new MetricBorder(), BorderFactory.createEmptyBorder(9, 12, 9, 12)));
            tile.add(safeLabel(labels[i]), BorderLayout.NORTH);
            JLabel value = heading(values[i], 27);
            tile.add(value, BorderLayout.CENTER);
            metrics.add(tile);
        }
        metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, 162));
        overview.add(metrics);
        overview.add(Box.createVerticalStrut(12));
        JPanel chartRow = new JPanel(new GridLayout(0, 2, 12, 12));
        JPanel chart = new JPanel(new BorderLayout());
        chart.add(heading("Next seven days · scheduled movement", 15), BorderLayout.NORTH);
        chart.add(new MovementChart(s.stays), BorderLayout.CENTER);
        JPanel readiness = stack();
        readiness.add(heading("Room readiness", 15));
        String[] states = {
            "Available", "Occupied", "Cleaning", "Maintenance"
        };
        long[] counts = {
            available, occupied, clean, maintenance
        };
        for (int i = 0; i<states.length; i++) {
            JLabel l = safeLabel(states[i] + "  " + counts[i]);
            l.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
            readiness.add(l);
            JProgressBar bar = new JProgressBar(0, Math.max(1, s.rooms.size()));
            bar.setValue((int) counts[i]);
            bar.setForeground(new Color(new int[] {
                0x059669, 0xD97706, 0xB8862D, 0xDC2626
            }
            [i]));
            bar.setPreferredSize(new Dimension(160, 10));
            bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 10));
            readiness.add(bar);
            readiness.add(Box.createVerticalStrut(8));
        }
        chartRow.add(chart);
        chartRow.add(readiness);
        alignStack(readiness);
        int chartHeight = Math.max(216, readiness.getPreferredSize().height + 16);
        chartRow.setPreferredSize(new Dimension(700, chartHeight));
        chartRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, chartHeight));
        overview.add(chartRow);
        overview.add(Box.createVerticalStrut(12));
        overview.add(heading("Upcoming arrivals", 16));
        boolean demo = workspace.isDemo();
        String[] arrivalCols = demo
                ? new String[] { "Reservation", "Guest ID", "Room ID", "Arrival", "Departure", "Total (INR)", "Record note" }
                : new String[] { "Reservation", "Guest ID", "Room ID", "Arrival", "Departure", "Total (INR)" };
        DefaultTableModel model = new DefaultTableModel(arrivalCols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        s.stays.stream().filter(o -> val(o, "bookingStatus").equals("CONFIRMED") && val(o, "checkIn").compareTo(d.toString()) >= 0).sorted(java.util.Comparator.comparing(o -> val(o, "checkIn"))).limit(12).forEach(o -> {
            String bookingId = val(o, "bookingId");
            if (demo) {
                String note = workspace.isSample("BOOKING", bookingId) ? workspace.sampleLabel() : "";
                model.addRow(new Object[] { bookingId, val(o, "customerId"), val(o, "roomId"), displayDate(val(o, "checkIn")), displayDate(val(o, "checkOut")), money(val(o, "totalAmount")), note });
            } else {
                model.addRow(new Object[] { bookingId, val(o, "customerId"), val(o, "roomId"), displayDate(val(o, "checkIn")), displayDate(val(o, "checkOut")), money(val(o, "totalAmount")) });
            }
        });
        JTable table = new RecordTable(model, () -> "No upcoming confirmed reservations in this snapshot");
        if (demo && table.getColumnModel().getColumnCount() > 6) table.getColumnModel().getColumn(6).setPreferredWidth(250);
        JScrollPane list = recordScroll(table);
        list.setPreferredSize(new Dimension(700, 170));
        overview.add(list);
        alignStack(overview);
        JScrollPane scroll = new JScrollPane(overview);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().addChangeListener(e -> {
            int width = scroll.getViewport().getExtentSize().width;
            if (width <= 0) return;
            int columns = width < 760 ? 2 : 4;
            int chartColumns = width < 760 ? 1 : 2;
            GridLayout metricLayout = (GridLayout) metrics.getLayout();
            GridLayout chartLayout = (GridLayout) chartRow.getLayout();
            if (metricLayout.getColumns() != columns || chartLayout.getColumns() != chartColumns) {
                metricLayout.setColumns(columns);
                chartLayout.setColumns(chartColumns);
                int metricHeight = columns == 2 ? 334 : 162;
                int chartsHeight = chartColumns == 1 ? chartHeight * 2 + 12 : chartHeight;
                metrics.setPreferredSize(new Dimension(1, metricHeight));
                metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, metricHeight));
                chartRow.setPreferredSize(new Dimension(1, chartsHeight));
                chartRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, chartsHeight));
                overview.revalidate();
            }
        });
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        workspace.content.add(scroll);
        workspace.content.revalidate();
        workspace.content.repaint();
    }

    private static final class DashboardStack extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 18; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(18, visible.height - 18); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    void dashboardFailure() {
        workspace.content.removeAll();
        workspace.content.add(safeLabel("Dashboard unavailable. Use Refresh to retry."), BorderLayout.NORTH);
        workspace.content.revalidate();
        workspace.content.repaint();
    }
}
