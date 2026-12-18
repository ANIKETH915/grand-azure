package ui.connected;

import javax.swing.*;
import java.awt.*;
import javax.swing.table.*;
import static ui.connected.ConnectedTheme.tone;

/** Shared Swing component construction and reservation label sizing. */
final class ConnectedUi {
    private ConnectedUi() {}

    static JLabel safeLabel(String text) {
        JLabel l = new JLabel();
        l.putClientProperty("html.disable", Boolean.TRUE);
        l.setText(text);
        return l;
    }

    static JLabel heading(String text, float size) {
        JLabel l = safeLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, size));
        return l;
    }

    static JPanel stack() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    static void alignStack(JPanel panel) {
        for (Component c : panel.getComponents()) if (c instanceof JComponent j) j.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    // Keep reservation text readable after layout and theme changes. The width reserve
    // is recalculated from the current font/text rather than freezing a label bounds.
    static JLabel reservationLabel(String text) {
        JLabel label = new JLabel() {
            @Override public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                return new Dimension(d.width + 14, d.height + 2);
            }
            @Override public Dimension getMinimumSize() {
                return new Dimension(0, getPreferredSize().height);
            }
            @Override public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setText(text);
        return label;
    }

    static JPanel reservationField(String label, JComponent input) {
        JPanel group = new JPanel(new BorderLayout(0, 4));
        JLabel caption = reservationLabel(label);
        caption.setLabelFor(input);
        group.add(caption, BorderLayout.NORTH);
        group.add(input, BorderLayout.CENTER);
        return group;
    }
    static JLabel muted(String text) {
        JLabel label = safeLabel(text);
        label.setForeground(new javax.swing.plaf.ColorUIResource(tone("muted")));
        return label;
    }

    static void surface(JPanel panel, int padding) {
        panel.setBorder(BorderFactory.createCompoundBorder(new MetricBorder(),
                BorderFactory.createEmptyBorder(padding, padding, padding, padding)));
    }

    static JPanel wrapRow(int gap, int vgap) {
        return new JPanel(new WrapFlow(gap, vgap));
    }

    /** FlowLayout's preferred height normally ignores wrapping. Reserve each actual row. */
    private static final class WrapFlow extends FlowLayout {
        WrapFlow(int gap, int vgap) { super(LEFT, gap, vgap); }
        @Override public Dimension preferredLayoutSize(Container target) { return measure(target); }
        @Override public Dimension minimumLayoutSize(Container target) { return measure(target); }
        private Dimension measure(Container target) {
            synchronized (target.getTreeLock()) {
                int width = target.getWidth();
                if (target.getParent() != null && target.getParent().getWidth() > 0)
                    width = target.getParent().getWidth();
                if (width <= 0) width = 640;
                Insets in = target.getInsets();
                int max = Math.max(1, width - in.left - in.right - 2 * getHgap());
                int rowWidth = 0, rowHeight = 0, height = 0, widest = 0;
                for (Component c : target.getComponents()) {
                    if (!c.isVisible()) continue;
                    Dimension size = c.getPreferredSize();
                    int next = rowWidth == 0 ? size.width : rowWidth + getHgap() + size.width;
                    if (rowWidth > 0 && next > max) {
                        height += rowHeight + getVgap();
                        widest = Math.max(widest, rowWidth);
                        rowWidth = 0; rowHeight = 0;
                    }
                    rowWidth = rowWidth == 0 ? size.width : rowWidth + getHgap() + size.width;
                    rowHeight = Math.max(rowHeight, size.height);
                }
                height += rowHeight;
                widest = Math.max(widest, rowWidth);
                return new Dimension(widest + in.left + in.right + 2 * getHgap(),
                        height + in.top + in.bottom + 2 * getVgap());
            }
        }
    }

    /** A record table expands across spare space, but preserves readable columns on narrow screens. */
    static class RecordTable extends JTable {
        private final java.util.function.Supplier<String> emptyText;
        RecordTable(TableModel model, java.util.function.Supplier<String> emptyText) {
            super(model);
            this.emptyText = emptyText;
            setRowHeight(40);
            setFillsViewportHeight(true);
            setAutoResizeMode(AUTO_RESIZE_SUBSEQUENT_COLUMNS);
            setShowVerticalLines(false);
            setIntercellSpacing(new Dimension(0, 1));
            getTableHeader().setReorderingAllowed(false);
        }
        @Override public boolean getScrollableTracksViewportWidth() {
            return getParent() instanceof JViewport viewport && viewport.getWidth() >= preferredColumnsWidth();
        }
        private int preferredColumnsWidth() {
            int width = 0;
            for (int i=0; i<getColumnCount(); i++) width += getColumnModel().getColumn(i).getPreferredWidth();
            return width;
        }
        @Override public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(preferredColumnsWidth(), d.height);
        }
        @Override public void doLayout() {
            if (getWidth() < preferredColumnsWidth()) {
                for (int i=0; i<getColumnCount(); i++) {
                    TableColumn c = getColumnModel().getColumn(i);
                    c.setWidth(c.getPreferredWidth());
                }
            } else super.doLayout();
        }
        @Override public String getToolTipText(java.awt.event.MouseEvent e) {
            int row = rowAtPoint(e.getPoint()), col = columnAtPoint(e.getPoint());
            if (row < 0 || col < 0) return null;
            Object value = getValueAt(row, col);
            return value == null ? null : "Value: " + value;
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getRowCount() != 0 || emptyText == null) return;
            Rectangle r = getVisibleRect();
            String message = emptyText.get();
            Graphics2D copy = (Graphics2D) g.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                copy.setColor(tone("muted"));
                copy.setFont(getFont().deriveFont(Font.PLAIN, 14f));
                FontMetrics fm = copy.getFontMetrics();
                copy.drawString(message, r.x + Math.max(12, (r.width - fm.stringWidth(message))/2),
                        r.y + Math.max(30, Math.min(r.height/2, 100)));
            } finally { copy.dispose(); }
        }
    }

    static JScrollPane recordScroll(JTable table) {
        JScrollPane pane = new JScrollPane(table);
        pane.setColumnHeaderView(table.getTableHeader());
        pane.setBorder(new MetricBorder());
        pane.getVerticalScrollBar().setUnitIncrement(24);
        pane.getHorizontalScrollBar().setUnitIncrement(32);
        return pane;
    }

    static void cellPadding(JLabel renderer, JTable table, boolean selected, boolean focus, int row) {
        if (!focus) renderer.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        if (!selected) {
            renderer.setForeground(table.getForeground());
            renderer.setBackground(row % 2 == 0 ? table.getBackground() : UIManager.getColor("Table.alternateRowColor"));
        }
    }
}
