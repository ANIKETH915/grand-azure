package ui.connected;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** Layouts whose height follows their width, so text wraps and cards move down on a narrow window. */
abstract class Fluid implements LayoutManager {
    final int gap;

    Fluid(int gap) { this.gap = gap; }

    /** Puts the children in place when apply is true; always returns the height they need inside this width. */
    abstract int arrange(List<Component> children, int x, int y, int width, int height, boolean apply);

    int wantedWidth(List<Component> children) {
        int widest = 0;
        for (Component c : children) widest = Math.max(widest, c.getPreferredSize().width);
        return widest;
    }

    private static List<Component> shown(Container box) {
        List<Component> out = new ArrayList<>();
        for (Component c : box.getComponents()) if (c.isVisible()) out.add(c);
        return out;
    }

    static int heightOf(Component c, int width) {
        if (c instanceof JTextArea area && area.getLineWrap()) {
            Insets in = area.getInsets();
            return textHeight(area, Math.max(1, width - in.left - in.right)) + in.top + in.bottom;
        }
        if (c instanceof Container box && !c.isPreferredSizeSet()) {
            if (box.getLayout() instanceof Fluid fluid) {
                Insets in = box.getInsets();
                return fluid.arrange(shown(box), 0, 0, Math.max(1, width - in.left - in.right), 0, false) + in.top + in.bottom;
            }
            if (box.getLayout() instanceof BorderLayout border) return borderHeight(box, border, width);
        }
        return c.getPreferredSize().height;
    }

    private static int borderHeight(Container box, BorderLayout layout, int width) {
        Insets in = box.getInsets();
        int inner = Math.max(1, width - in.left - in.right), sides = 0, middle = 0, total = in.top + in.bottom;
        for (String side : new String[] {BorderLayout.WEST, BorderLayout.EAST}) {
            Component c = layout.getLayoutComponent(side);
            if (c == null || !c.isVisible()) continue;
            sides += c.getPreferredSize().width + layout.getHgap();
            middle = Math.max(middle, c.getPreferredSize().height);
        }
        Component centre = layout.getLayoutComponent(BorderLayout.CENTER);
        if (centre != null && centre.isVisible()) middle = Math.max(middle, heightOf(centre, Math.max(1, inner - sides)));
        for (String edge : new String[] {BorderLayout.NORTH, BorderLayout.SOUTH}) {
            Component c = layout.getLayoutComponent(edge);
            if (c != null && c.isVisible()) total += heightOf(c, inner) + layout.getVgap();
        }
        return total + middle;
    }

    private static int textHeight(JTextArea area, int width) {
        var root = area.getUI().getRootView(area);
        root.setSize(width, Integer.MAX_VALUE);
        return (int) Math.ceil(root.getPreferredSpan(javax.swing.text.View.Y_AXIS));
    }

    @Override public void layoutContainer(Container box) {
        Insets in = box.getInsets();
        arrange(shown(box), in.left, in.top, box.getWidth() - in.left - in.right, box.getHeight() - in.top - in.bottom, true);
    }

    @Override public Dimension preferredLayoutSize(Container box) {
        Insets in = box.getInsets();
        List<Component> children = shown(box);
        int wanted = wantedWidth(children), width = box.getWidth() > 0 ? box.getWidth() - in.left - in.right : wanted;
        return new Dimension(wanted + in.left + in.right, arrange(children, 0, 0, Math.max(1, width), 0, false) + in.top + in.bottom);
    }

    @Override public Dimension minimumLayoutSize(Container box) { return new Dimension(0, 0); }
    @Override public void addLayoutComponent(String name, Component c) {}
    @Override public void removeLayoutComponent(Component c) {}

    /** One under another, each as wide as the box. */
    static final class Stack extends Fluid {
        Stack(int gap) { super(gap); }

        @Override int arrange(List<Component> children, int x, int y, int width, int height, boolean apply) {
            int top = 0;
            for (Component c : children) {
                if (top > 0) top += gap;
                int h = heightOf(c, width);
                if (apply) c.setBounds(x, y + top, width, h);
                top += h;
            }
            return top;
        }
    }

    /**
     * Side by side. Each column is 0 for the child's own width, a small number for its share of what is left,
     * or 40 and more for a width in pixels. Under the narrow limit the columns go one under another.
     */
    static final class Cols extends Fluid {
        private final double[] columns;
        private int narrow, spare;
        private boolean stretch, middle;

        Cols(int gap, double... columns) {
            super(gap);
            this.columns = columns;
        }

        Cols under(int limit) { narrow = limit; return this; }
        /** Leaves the last part out when there is less room than this. */
        Cols lastFrom(int limit) { spare = limit; return this; }
        Cols stretched() { stretch = true; return this; }
        Cols middle() { middle = true; return this; }

        @Override int wantedWidth(List<Component> children) {
            int total = 0;
            for (int i = 0; i < children.size(); i++) total += (i > 0 ? gap : 0) + (columns[i % columns.length] >= 40 ? (int) columns[i % columns.length] : children.get(i).getPreferredSize().width);
            return total;
        }

        @Override int arrange(List<Component> children, int x, int y, int width, int height, boolean apply) {
            if (width < spare) {
                Component last = children.get(children.size() - 1);
                if (apply) last.setBounds(0, 0, 0, 0);
                children = children.subList(0, children.size() - 1);
            }
            if (width < narrow) return new Stack(gap).arrange(children, x, y, width, height, apply);
            int n = children.size(), left = width - gap * Math.max(0, n - 1);
            double shares = 0;
            int[] widths = new int[n];
            for (int i = 0; i < n; i++) {
                double column = columns[i % columns.length];
                if (column == 0) widths[i] = children.get(i).getPreferredSize().width;
                else if (column >= 40) widths[i] = (int) column;
                else shares += column;
                left -= widths[i];
            }
            for (int i = 0; i < n; i++) {
                double column = columns[i % columns.length];
                if (column > 0 && column < 40) widths[i] = Math.max(0, (int) (left * column / shares));
            }
            int[] heights = new int[n];
            int tallest = 0;
            for (int i = 0; i < n; i++) tallest = Math.max(tallest, heights[i] = heightOf(children.get(i), widths[i]));
            if (apply) {
                int full = Math.max(tallest, stretch ? height : 0), at = x;
                for (int i = 0; i < n; i++) {
                    int h = stretch ? full : heights[i];
                    children.get(i).setBounds(at, y + (middle ? (Math.max(tallest, height) - h) / 2 : 0), widths[i], h);
                    at += widths[i] + gap;
                }
            }
            return tallest;
        }
    }

    /** As many equal cells in a row as fit. */
    static final class Cells extends Fluid {
        private final int least, most;

        Cells(int gap, int least, int most) {
            super(gap);
            this.least = least;
            this.most = most;
        }

        @Override int wantedWidth(List<Component> children) { return least; }

        @Override int arrange(List<Component> children, int x, int y, int width, int height, boolean apply) {
            int n = Math.max(1, Math.min(most, (width + gap) / (least + gap))), cell = (width - gap * (n - 1)) / n, top = 0;
            for (int i = 0; i < children.size(); i += n) {
                int tallest = 0;
                for (int j = i; j < Math.min(i + n, children.size()); j++) tallest = Math.max(tallest, heightOf(children.get(j), cell));
                if (top > 0) top += gap;
                if (apply) for (int j = i; j < Math.min(i + n, children.size()); j++) children.get(j).setBounds(x + (j - i) * (cell + gap), y + top, cell, tallest);
                top += tallest;
            }
            return top;
        }
    }

    /** Like words in a line: each child keeps its own width and wraps when the line is full. */
    static final class Flow extends Fluid {
        private final double align;

        Flow(int gap) { this(gap, 0); }

        /** Align 0 starts the lines at the left, .5 centres them and 1 ends them at the right. */
        Flow(int gap, double align) {
            super(gap);
            this.align = align;
        }

        @Override int wantedWidth(List<Component> children) {
            int total = 0;
            for (Component c : children) total += (total > 0 ? gap : 0) + c.getPreferredSize().width;
            return total;
        }

        @Override int arrange(List<Component> children, int x, int y, int width, int height, boolean apply) {
            int top = 0;
            for (int i = 0; i < children.size(); ) {
                int used = 0, tallest = 0, end = i;
                while (end < children.size()) {
                    int w = Math.min(width, children.get(end).getPreferredSize().width);
                    if (end > i && used + gap + w > width) break;
                    used += (end > i ? gap : 0) + w;
                    tallest = Math.max(tallest, heightOf(children.get(end), w));
                    end++;
                }
                if (top > 0) top += Math.min(gap, 8);
                if (apply) {
                    int at = x + (int) ((width - used) * align);
                    for (Component c : children.subList(i, end)) {
                        int w = Math.min(width, c.getPreferredSize().width), h = heightOf(c, w);
                        c.setBounds(at, y + top + (tallest - h) / 2, w, h);
                        at += w + gap;
                    }
                }
                top += tallest;
                i = end;
            }
            return top;
        }
    }

    /** A page or list that is as wide as its scroll pane and as tall as it needs to be. */
    static class Column extends JPanel implements Scrollable {
        Column(int gap) {
            super(new Stack(gap));
            setOpaque(false);
        }

        @Override public Dimension getPreferredSize() {
            int width = getParent() instanceof JViewport port && port.getWidth() > 0 ? port.getWidth() : getWidth();
            return width > 0 ? new Dimension(width, heightOf(this, width)) : super.getPreferredSize();
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle seen, int way, int direction) { return 28; }
        @Override public int getScrollableBlockIncrement(Rectangle seen, int way, int direction) { return Math.max(28, seen.height - 60); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
}
