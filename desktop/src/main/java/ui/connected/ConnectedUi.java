package ui.connected;

import static ui.connected.ConnectedTheme.*;

import java.awt.*;
import java.awt.event.*;
import java.awt.font.TextAttribute;
import java.awt.geom.*;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.accessibility.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/** The hotel's own buttons, cards, chips and plates. Every part reads its colour while painting, so both themes share one tree. */
final class ConnectedUi {
    private ConnectedUi() {}

    static Graphics2D pen(Graphics g) {
        Graphics2D p = (Graphics2D) g.create();
        p.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        p.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        p.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        p.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return p;
    }

    static Font spaced(Font font, double tracking) { return font.deriveFont(Map.of(TextAttribute.TRACKING, tracking)); }

    static EmptyBorder pad(int top, int left, int bottom, int right) { return new EmptyBorder(top, left, bottom, right); }

    static <T extends JComponent> T padded(T c, int top, int left, int bottom, int right) {
        c.setBorder(pad(top, left, bottom, right));
        return c;
    }

    /* ---- Words ---- */

    /** Guest names and notes are shown as typed: Swing must never read them as HTML. */
    static class Words extends JLabel {
        private String tone;

        Words(String text, Font font, String tone) {
            putClientProperty("html.disable", Boolean.TRUE);
            this.tone = tone;
            setFont(font);
            setText(text);
        }

        void tone(String next) { tone = next; repaint(); }
        /** Letters come out slightly wider at some display scales, so a little room is kept for the last one. */
        @Override public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(d.width + (d.width == 0 ? 0 : 2 + d.width / 40), d.height);
        }
        @Override public Color getForeground() { return tone == null ? super.getForeground() : ConnectedTheme.tone(tone); }
        @Override public void updateUI() { Font keep = getFont(); super.updateUI(); if (tone != null) setFont(keep); }
    }

    static Words text(String s) { return new Words(s, sans(BODY), "text"); }
    static Words strong(String s) { return new Words(s, bold(BODY), "text"); }
    static Words muted(String s) { return new Words(s, sans(14.5), "muted"); }
    static Words words(String s, Font font, String tone) { return new Words(s, font, tone); }
    static Words title(String s, double size) { return new Words(s, serif(size), "text"); }

    static <T extends JLabel> T with(T label, Icon icon) {
        label.setIcon(icon);
        label.setIconTextGap(8);
        return label;
    }

    static <T extends JLabel> T right(T label) { label.setHorizontalAlignment(SwingConstants.RIGHT); return label; }
    static <T extends JLabel> T centre(T label) { label.setHorizontalAlignment(SwingConstants.CENTER); return label; }

    /** Text that wraps to its column. */
    static final class Para extends JTextArea {
        private String tone;

        Para(String text, Font font, String tone) {
            super(text);
            this.tone = tone;
            setFont(font);
            setLineWrap(true);
            setWrapStyleWord(true);
            setEditable(false);
            setFocusable(false);
            setOpaque(false);
            setBorder(null);
            setCursor(Cursor.getDefaultCursor());
        }

        void tone(String next) { tone = next; repaint(); }
        @Override public Color getForeground() { return tone == null ? super.getForeground() : ConnectedTheme.tone(tone); }
        @Override public void updateUI() { Font keep = getFont(); super.updateUI(); if (tone != null) { setFont(keep); setBorder(null); setOpaque(false); } }
        @Override public Dimension getMinimumSize() { return new Dimension(0, 0); }
        /** Its hidden caret would otherwise scroll the page to itself. */
        @Override public void scrollRectToVisible(Rectangle r) {}
    }

    static Para para(String text) { return new Para(text, sans(14.5), "muted"); }
    static Para para(String text, Font font, String tone) { return new Para(text, font, tone); }

    /* ---- Boxes ---- */

    static JPanel clear(LayoutManager layout, Component... parts) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        for (Component c : parts) if (c != null) p.add(c);
        return p;
    }

    static JPanel stack(int gap, Component... parts) { return clear(new Fluid.Stack(gap), parts); }
    static JPanel flow(int gap, Component... parts) { return clear(new Fluid.Flow(gap), parts); }

    /** Something on the left that takes the room, something on the right at its own width. */
    static JPanel ends(Component left, Component right) { return clear(new Fluid.Cols(14, 1, 0).middle(), left, right); }

    static class Card extends JPanel {
        String fill, line;
        final int arc;

        Card(LayoutManager layout, String fill, String line, int arc) {
            super(layout);
            this.fill = fill;
            this.line = line;
            this.arc = arc;
            setOpaque(false);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            Shape box = new RoundRectangle2D.Double(.5, .5, getWidth() - 1, getHeight() - 1, arc * 2, arc * 2);
            if (fill != null) { p.setColor(tone(fill)); p.fill(box); }
            decorate(p);
            if (line != null) { p.setColor(tone(line)); p.draw(box); }
            p.dispose();
        }

        void decorate(Graphics2D p) {}
    }

    static Card card(int gap, Component... parts) {
        Card c = padded(new Card(new Fluid.Stack(gap), "surface", "border", 9), 18, 20, 18, 20);
        for (Component part : parts) if (part != null) c.add(part);
        return c;
    }

    /** A white panel with a stone heading band. */
    static JPanel banded(String heading, JComponent inside) {
        Card c = new Card(new Fluid.Stack(0), "surface", "border", 9) {
            @Override void decorate(Graphics2D p) {
                p.setColor(tone("band"));
                p.fill(new RoundRectangle2D.Double(.5, .5, getWidth() - 1, 48, 18, 18));
                p.setColor(tone("surface"));
                p.fill(new Rectangle2D.Double(1, 38, getWidth() - 2, 14));
                p.setColor(tone("band"));
                p.fill(new Rectangle2D.Double(1, 20, getWidth() - 2, 18));
                p.setColor(tone("border"));
                p.draw(new Line2D.Double(0, 38.5, getWidth(), 38.5));
            }
        };
        Words h = padded(strong(heading), 0, 20, 0, 20);
        h.setPreferredSize(new Dimension(200, 39));
        c.add(h);
        c.add(inside);
        return c;
    }

    static JComponent rule(String tone) {
        JComponent line = new JComponent() {
            @Override protected void paintComponent(Graphics g) { g.setColor(ConnectedTheme.tone(tone)); g.fillRect(0, 0, getWidth(), 1); }
        };
        line.setPreferredSize(new Dimension(20, 1));
        return line;
    }

    static JScrollPane scroll(JComponent content) {
        JScrollPane s = new JScrollPane(content, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        s.setBorder(null);
        s.setOpaque(false);
        s.getViewport().setOpaque(false);
        return s;
    }

    /** Replacing the control someone just used would send the keyboard to the first one in the window, so the page takes it. */
    static void keepKeyboard(Component leaving) {
        Component focused = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focused != null && SwingUtilities.isDescendingFrom(focused, leaving) && SwingUtilities.getAncestorOfClass(Page.class, leaving) instanceof Page page) SwingUtilities.invokeLater(page::requestFocusInWindow);
    }

    /** The chosen line of a list, when it is on the page. */
    static Row chosenRow(Container box) {
        for (Component c : box.getComponents()) {
            Row found = c instanceof Row r && r.on() ? r : c instanceof Container inside ? chosenRow(inside) : null;
            if (found != null) return found;
        }
        return null;
    }

    static void swap(JComponent box, Component... parts) {
        keepKeyboard(box);
        box.removeAll();
        for (Component c : parts) if (c != null) box.add(c);
        box.revalidate();
        box.repaint();
    }

    /* ---- Buttons ---- */

    enum Look { MAIN, OUTLINE, LINK, DANGER, GOLD, DARK }

    static class Btn extends JButton {
        final Look look;
        final int height;
        private final String iconName;

        Btn(String text, String icon, Look look, int height) {
            putClientProperty("html.disable", Boolean.TRUE);
            this.look = look;
            this.height = height;
            iconName = icon;
            setText(text);
            setFont(look == Look.OUTLINE || look == Look.LINK ? sans(BODY) : bold(BODY));
            if (icon != null) setIcon(Icons.of(icon, 17, this::ink));
            if (icon != null) setDisabledIcon(getIcon());
            setIconTextGap(8);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setMargin(new Insets(0, 0, 0, 0));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            if (look == Look.LINK || look == Look.DANGER) setHorizontalAlignment(LEFT);
            boolean bare = text == null || text.isEmpty();
            setBorder(look == Look.LINK ? pad(2, 3, 2, 3) : bare ? pad(0, 10, 0, 10) : pad(0, 16, 0, 16));
        }

        Color ink() {
            Color c = switch (look) {
                case MAIN -> tone("on-action");
                case OUTLINE -> tone("text");
                case LINK -> tone("brand");
                case DANGER -> tone("bad-ink");
                case GOLD -> tone("ink");
                case DARK -> tone("white");
            };
            return isEnabled() ? c : fade(c, .55);
        }

        @Override public Color getForeground() { return look == null ? super.getForeground() : ink(); }

        @Override public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(d.width + 2, Math.max(height, look == Look.LINK ? d.height : 0));
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            boolean hot = isEnabled() && getModel().isRollover(), down = getModel().isPressed();
            if (!isEnabled() && look != Look.LINK) p.setComposite(AlphaComposite.SrcOver.derive(.6f));
            Shape box = new RoundRectangle2D.Double(.5, .5, getWidth() - 1, getHeight() - 1, 14, 14);
            switch (look) {
                case MAIN -> { p.setColor(tone(hot ? "action-hover" : "action")); p.fill(box); p.setColor(tone("action-line")); p.draw(box); }
                case OUTLINE -> { p.setColor(tone(hot ? "band" : "surface")); p.fill(box); p.setColor(tone("border-strong")); p.draw(box); }
                case GOLD -> {
                    p.setPaint(new GradientPaint(0, 0, new Color(hot ? 0xE6C07A : 0xD9AF62), 0, getHeight(), new Color(hot ? 0xCB9A45 : 0xBD8B34)));
                    p.fill(box);
                    p.setColor(new Color(0xE6C78C));
                    p.draw(box);
                }
                case DARK -> { if (hot) { p.setColor(fade(CHAMPAGNE, .16)); p.fill(box); } p.setColor(new Color(0xA98A50)); p.draw(box); }
                case LINK, DANGER -> { if (hot) { p.setColor(tone("band")); p.fill(box); } }
            }
            if (down) { p.setColor(fade(Color.BLACK, .08)); p.fill(box); }
            if (isFocusOwner()) focus(p, getWidth(), getHeight(), look == Look.DARK || look == Look.GOLD ? new Color(0xE3BE78) : tone("brand"));
            if (!isEnabled()) label(p);
            p.dispose();
            // The look and feel greys disabled words in one colour for every button, which is lost on navy.
            if (isEnabled()) super.paintComponent(g);
        }

        private void label(Graphics2D p) {
            Rectangle room = SwingUtilities.calculateInnerArea(this, null), icon = new Rectangle(), words = new Rectangle();
            FontMetrics m = p.getFontMetrics(getFont());
            String fits = SwingUtilities.layoutCompoundLabel(this, m, getText(), getIcon(), getVerticalAlignment(), getHorizontalAlignment(), getVerticalTextPosition(), getHorizontalTextPosition(), room, icon, words, getIconTextGap());
            p.setComposite(AlphaComposite.SrcOver);
            if (getIcon() != null) getIcon().paintIcon(this, p, icon.x, icon.y);
            p.setFont(getFont());
            p.setColor(look == Look.MAIN ? tone("on-action") : ink());
            p.drawString(fits, words.x, words.y + m.getAscent());
        }
    }

    static void focus(Graphics2D p, int w, int h, Color c) {
        p.setComposite(AlphaComposite.SrcOver);
        p.setColor(c);
        p.setStroke(new BasicStroke(2));
        p.draw(new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 11, 11));
    }

    static Btn press(Btn b, Runnable action) { b.addActionListener(e -> action.run()); return b; }
    static Btn main(String text, String icon, Runnable action) { return press(new Btn(text, icon, Look.MAIN, 42), action); }
    static Btn outline(String text, String icon, Runnable action) { return press(new Btn(text, icon, Look.OUTLINE, 42), action); }
    static Btn small(String text, String icon, Runnable action) { return press(new Btn(text, icon, Look.OUTLINE, 36), action); }
    static Btn link(String text, String icon, Runnable action) { return press(new Btn(text, icon, Look.LINK, 28), action); }
    static Btn danger(String text, String icon, Runnable action) { return press(new Btn(text, icon, Look.DANGER, 30), action); }

    static <T extends AbstractButton> T named(T b, String name) {
        b.setToolTipText(name);
        b.getAccessibleContext().setAccessibleName(name);
        return b;
    }

    static <T extends JComponent> T enabled(T c, boolean on) { c.setEnabled(on); return c; }

    /* ---- Chips, plates and emblems ---- */

    /** A short state: a coloured label with an icon, a dot when there is none, or only words when the icon is empty. */
    static final class Chip extends JLabel {
        private final String tone;

        Chip(String text, String tone, String icon) {
            putClientProperty("html.disable", Boolean.TRUE);
            this.tone = tone;
            setText(text);
            setFont(sans(14));
            setIcon(icon == null ? dot(tone) : icon.isEmpty() ? null : Icons.of(icon, 14, tone + "-ink"));
            setIconTextGap(6);
            setBorder(pad(3, 8, 3, 9));
        }

        @Override public Color getForeground() { return tone == null ? super.getForeground() : ConnectedTheme.tone(tone + "-ink"); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            p.setColor(ConnectedTheme.tone(tone + "-tint"));
            p.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 10, 10));
            p.dispose();
            super.paintComponent(g);
        }
    }

    static Icon dot(String tone) {
        return new Icon() {
            @Override public int getIconWidth() { return 8; }
            @Override public int getIconHeight() { return 8; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D p = pen(g);
                p.setColor(ConnectedTheme.tone(tone));
                p.fill(new Ellipse2D.Double(x, y, 8, 8));
                p.dispose();
            }
        };
    }

    static Shape ticket(double x, double y, double w, double h, double cut) {
        Path2D p = new Path2D.Double();
        p.moveTo(x + cut, y);
        p.lineTo(x + w - cut, y);
        p.quadTo(x + w - cut, y + cut, x + w, y + cut);
        p.lineTo(x + w, y + h - cut);
        p.quadTo(x + w - cut, y + h - cut, x + w - cut, y + h);
        p.lineTo(x + cut, y + h);
        p.quadTo(x + cut, y + h - cut, x, y + h - cut);
        p.lineTo(x, y + cut);
        p.quadTo(x + cut, y + cut, x + cut, y);
        p.closePath();
        return p;
    }

    static void write(Graphics2D p, String s, Font font, double centreX, double centreY) {
        p.setFont(font);
        FontMetrics m = p.getFontMetrics();
        p.drawString(s, (float) (centreX - m.stringWidth(s) / 2.0), (float) (centreY + (m.getAscent() - m.getDescent()) / 2.0));
    }

    /** The brass number plate on a room's door. */
    static JComponent plate(String number) {
        JComponent plate = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                int w = getWidth(), h = getHeight();
                p.setPaint(new LinearGradientPaint(0, 0, w, h, new float[] {0, .5f, 1}, new Color[] {new Color(0xE3C27C), new Color(0xCDA353), new Color(0xDDB968)}));
                Shape s = ticket(1, 1, w - 2, h - 2, 6);
                p.fill(s);
                p.setColor(new Color(0x9A6F22));
                p.draw(s);
                p.setColor(new Color(154, 111, 34, 150));
                p.draw(ticket(4, 4, w - 8, h - 8, 5));
                p.setColor(new Color(0x2A1D06));
                write(p, number, bold(number.length() > 5 ? 13 : 17.5), w / 2.0, h / 2.0);
                p.dispose();
            }
        };
        plate.setPreferredSize(new Dimension(66, 36));
        return plate;
    }

    /** A guest's initials inside gold rings. */
    static JComponent monogram(String name, int size, boolean onNavy) {
        String initials = initials(name);
        JComponent m = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                double s = Math.min(getWidth(), getHeight()), x = (getWidth() - s) / 2, y = (getHeight() - s) / 2;
                p.setColor(onNavy ? NAVY : tone("surface"));
                p.fill(new Ellipse2D.Double(x, y, s, s));
                p.setColor(onNavy ? CHAMPAGNE : tone("gold"));
                p.setStroke(new BasicStroke(1.6f));
                p.draw(new Ellipse2D.Double(x + 1, y + 1, s - 2, s - 2));
                p.setStroke(new BasicStroke(.9f));
                p.draw(new Ellipse2D.Double(x + s * .07, y + s * .07, s * .86, s * .86));
                p.draw(new Ellipse2D.Double(x + s * .12, y + s * .12, s * .76, s * .76));
                p.setColor(onNavy ? CHAMPAGNE : tone("text"));
                write(p, initials, serif(s * .31), x + s / 2, y + s / 2);
                p.dispose();
            }
        };
        m.setPreferredSize(new Dimension(size, size));
        return m;
    }

    static String initials(String name) {
        String[] parts = name.strip().split("\\s+");
        String first = parts[0].isEmpty() ? "?" : new String(Character.toChars(parts[0].codePointAt(0)));
        String last = parts.length > 1 ? new String(Character.toChars(parts[parts.length - 1].codePointAt(0))) : "";
        return (first + last).toUpperCase(java.util.Locale.ROOT);
    }

    /** The navy sign at the top of a room's card. */
    static JComponent plaque(String title, String note) {
        JPanel sign = new JPanel(new Fluid.Stack(0)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                int w = getWidth(), h = getHeight();
                p.setPaint(new GradientPaint(0, 0, NAVY_DEEP, w, h, new Color(0x163049)));
                p.fill(new Rectangle2D.Double(1, 1, w - 2, h - 2));
                p.setColor(GOLD);
                p.setStroke(new BasicStroke(1.6f));
                p.draw(ticket(2, 2, w - 4, h - 4, 9));
                p.setStroke(new BasicStroke(.8f));
                p.setColor(CHAMPAGNE);
                p.draw(ticket(6, 6, w - 12, h - 12, 9));
                for (double x : new double[] {15, w - 15}) p.fill(new Ellipse2D.Double(x - 2.5, h / 2.0 - 2.5, 5, 5));
                p.dispose();
            }
        };
        sign.setOpaque(false);
        sign.setBorder(pad(15, 24, 15, 24));
        sign.add(centre(words(title, serif(25), "white")));
        sign.add(centre(words(note, sans(BODY), "nav")));
        return sign;
    }

    /** A sheet of hotel paper: a gold line inside the edge and, at the top, the emblem in its own arch. */
    static final class Paper extends JPanel {
        private final boolean arch;

        Paper(boolean arch, int gap, Component... parts) {
            super(new Fluid.Stack(gap));
            this.arch = arch;
            setOpaque(false);
            setBorder(pad(arch ? 74 : 28, 25, 26, 25));
            for (Component c : parts) if (c != null) add(c);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            int w = getWidth(), h = getHeight(), top = arch ? 45 : 0;
            p.setColor(tone("surface"));
            Shape sheet = new RoundRectangle2D.Double(.5, top + .5, w - 1, h - top - 1, 6, 6);
            Shape bump = new Arc2D.Double(w / 2.0 - 54, 1, 108, 108, 0, 180, Arc2D.OPEN);
            p.fill(sheet);
            if (arch) p.fill(bump);
            p.setColor(tone("gold-line"));
            p.draw(sheet);
            p.draw(ticket(7.5, top + 7.5, w - 15, h - top - 15, 13));
            if (arch) {
                p.setColor(tone("surface"));
                p.fill(new Rectangle2D.Double(w / 2.0 - 53, top - 1, 106, 11));
                p.setColor(tone("gold-line"));
                p.draw(bump);
                p.draw(new Arc2D.Double(w / 2.0 - 48, 7, 96, 96, 0, 180, Arc2D.OPEN));
                Icons.emblem(p, w / 2.0 - 18, 13, 36, tone("gold"));
            }
            p.dispose();
        }
    }

    /** Name on the left, value on the right. */
    static JPanel fact(String name, Component value) { return clear(new Fluid.Cols(14, 0, 1).middle(), muted(name), value); }

    static JPanel fact(String name, String value) { return fact(name, right(strong(value))); }

    static JPanel facts(int gap, String... pairs) {
        JPanel p = stack(gap);
        for (int i = 0; i < pairs.length; i += 2) if (pairs[i + 1] != null && !pairs[i + 1].isEmpty()) p.add(fact(pairs[i], pairs[i + 1]));
        return p;
    }

    /** A chip kept at its own size at the right end of a line. */
    static JPanel atEnd(Component c) { return clear(new Fluid.Flow(6, 1), c); }

    /* ---- Choosing ---- */

    /** Tabs with an underline, and a count when it is known. */
    static final class Tabs extends JPanel {
        private final String[] names;
        private final Integer[] counts;
        private final IntConsumer onPick;
        private int chosen;

        Tabs(int chosen, IntConsumer onPick, String... names) {
            super(new Fluid.Flow(4));
            this.names = names;
            this.chosen = chosen;
            this.onPick = onPick;
            counts = new Integer[names.length];
            setOpaque(false);
            for (int i = 0; i < names.length; i++) add(new Tab(i));
        }

        void count(int i, Integer n) {
            counts[i] = n;
            revalidate();
            repaint();
        }

        void choose(int i) {
            chosen = i;
            repaint();
        }

        private final class Tab extends JButton {
            private final int at;

            Tab(int at) {
                this.at = at;
                setContentAreaFilled(false);
                setBorderPainted(false);
                setFocusPainted(false);
                setRolloverEnabled(true);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                getAccessibleContext().setAccessibleName(names[at]);
                addActionListener(e -> { if (chosen != at) onPick.accept(at); });
            }

            private String number() { return counts[at] == null ? "" : String.valueOf(counts[at]); }

            @Override public Dimension getPreferredSize() {
                int w = getFontMetrics(bold(BODY)).stringWidth(names[at]) + 26;
                if (counts != null && counts[at] != null) w += Math.max(24, getFontMetrics(sans(14)).stringWidth(number()) + 14) + 7;
                return new Dimension(w, 42);
            }

            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                boolean on = chosen == at;
                p.setFont(on ? bold(BODY) : sans(BODY));
                p.setColor(tone(on || getModel().isRollover() ? "text" : "muted"));
                FontMetrics m = p.getFontMetrics();
                float base = 18 + (m.getAscent() - m.getDescent()) / 2f;
                p.drawString(names[at], 13f, base);
                if (counts[at] != null) {
                    int w = Math.max(24, p.getFontMetrics(sans(14)).stringWidth(number()) + 14), x = 13 + m.stringWidth(names[at]) + 7;
                    p.setColor(tone(on ? "action" : "band"));
                    p.fill(new RoundRectangle2D.Double(x, 7, w, 22, 22, 22));
                    p.setColor(tone(on ? "on-action" : "muted"));
                    write(p, number(), on ? bold(14) : sans(14), x + w / 2.0, 18);
                }
                if (on) { p.setColor(tone("text")); p.fill(new Rectangle2D.Double(0, 39, getWidth(), 3)); }
                if (isFocusOwner()) focus(p, getWidth(), 37, tone("brand"));
                p.dispose();
            }
        }
    }

    /** Two or three views side by side, one pressed in. */
    static final class Toggle extends JPanel {
        private int chosen;

        Toggle(int chosen, IntConsumer onPick, String... names) {
            super(new Fluid.Cols(0, 0));
            this.chosen = chosen;
            setOpaque(false);
            setBorder(pad(3, 3, 3, 3));
            for (int i = 0; i < names.length; i++) {
                int at = i;
                JButton b = new JButton(names[i]) {
                    @Override protected void paintComponent(Graphics g) {
                        boolean on = Toggle.this.chosen == at;
                        if (on || isFocusOwner()) {
                            Graphics2D p = pen(g);
                            Shape box = new RoundRectangle2D.Double(.5, .5, getWidth() - 1, getHeight() - 1, 12, 12);
                            if (on) { p.setColor(tone("surface")); p.fill(box); p.setColor(tone("border")); p.draw(box); }
                            if (isFocusOwner()) focus(p, getWidth(), getHeight(), tone("brand"));
                            p.dispose();
                        }
                        super.paintComponent(g);
                    }
                    @Override public Color getForeground() { return tone(Toggle.this.chosen == at || getModel().isRollover() ? "text" : "muted"); }
                };
                b.setFont(sans(BODY));
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.setBorder(pad(6, 14, 6, 14));
                b.addActionListener(e -> {
                    this.chosen = at;
                    repaint();
                    onPick.accept(at);
                });
                add(b);
            }
        }

        void choose(int i) { chosen = i; repaint(); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            p.setColor(tone("band"));
            p.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 16, 16));
            p.dispose();
        }
    }

    /** One of several answers, each in its own box. */
    static final class Answers extends JPanel {
        private int chosen;

        Answers(int perRow, int chosen, String... names) {
            super(new Fluid.Cells(8, 60, perRow));
            this.chosen = chosen;
            setOpaque(false);
            for (int i = 0; i < names.length; i++) {
                int at = i;
                JButton b = new JButton(names[i]) {
                    @Override protected void paintComponent(Graphics g) {
                        Graphics2D p = pen(g);
                        boolean on = Answers.this.chosen == at;
                        Shape box = new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 14, 14);
                        p.setColor(tone(on ? "band" : "surface"));
                        p.fill(box);
                        p.setColor(tone(on ? "gold" : "border-strong"));
                        p.setStroke(new BasicStroke(on ? 2 : 1));
                        p.draw(box);
                        if (isFocusOwner()) focus(p, getWidth(), getHeight(), tone("brand"));
                        p.dispose();
                        setFont(on ? bold(14.5) : sans(14.5));
                        super.paintComponent(g);
                    }
                    @Override public Color getForeground() { return tone("text"); }
                };
                b.setFont(sans(14.5));
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setMargin(new Insets(0, 0, 0, 0));
                b.setBorder(pad(11, 4, 11, 4));
                b.addActionListener(e -> {
                    this.chosen = at;
                    repaint();
                });
                add(b);
            }
        }

        int chosen() { return chosen; }
    }

    /** A line you can pick from a list, with the mouse or the arrow keys. */
    static class Row extends JPanel implements Accessible {
        private final Runnable onPick;
        private boolean on, hot;

        Row(LayoutManager layout, String spoken, boolean on, Runnable onPick) {
            super(layout);
            this.on = on;
            this.onPick = onPick;
            setOpaque(false);
            setFocusable(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(spoken);
            addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { if (SwingUtilities.isLeftMouseButton(e)) { requestFocusInWindow(); onPick.run(); } }
                @Override public void mouseEntered(MouseEvent e) { hot = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hot = false; repaint(); }
            });
            addFocusListener(new FocusListener() {
                @Override public void focusGained(FocusEvent e) { scrollRectToVisible(new Rectangle(0, 0, getWidth(), getHeight())); repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
            key("ENTER", onPick);
            key("SPACE", onPick);
            key("DOWN", () -> step(1));
            key("UP", () -> step(-1));
        }

        private void key(String stroke, Runnable action) {
            getInputMap().put(KeyStroke.getKeyStroke(stroke), stroke);
            getActionMap().put(stroke, new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) { action.run(); }
            });
        }

        private void step(int by) {
            Container list = getParent();
            for (int i = list.getComponentZOrder(this) + by; i >= 0 && i < list.getComponentCount(); i += by) {
                if (list.getComponent(i) instanceof Row next) {
                    next.requestFocusInWindow();
                    next.onPick.run();
                    return;
                }
            }
        }

        boolean on() { return on; }
        boolean hot() { return hot; }
        void on(boolean value) { if (on != value) { on = value; repaint(); } }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            background(p);
            if (isFocusOwner()) focus(p, getWidth(), getHeight(), tone("brand"));
            p.dispose();
        }

        void background(Graphics2D p) {
            int w = getWidth(), h = getHeight();
            if (on || hot) { p.setColor(tone(on ? "info-tint" : "subtle")); p.fillRect(0, 0, w, h); }
            p.setColor(tone("border"));
            p.fillRect(0, h - 1, w, 1);
            if (on) { p.setColor(tone("brand")); p.draw(new Rectangle2D.Double(.5, .5, w - 1.5, h - 1.5)); }
        }

        @Override public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) accessibleContext = new AccessibleJPanel() {
                @Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PUSH_BUTTON; }
            };
            return accessibleContext;
        }
    }

    /** A row drawn as its own small card with a gold edge when chosen. */
    static class Tile extends Row {
        Tile(LayoutManager layout, String spoken, boolean on, Runnable onPick) { super(layout, spoken, on, onPick); }

        @Override void background(Graphics2D p) {
            Shape box = new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 12, 12);
            p.setColor(tone(on() ? "band" : hot() ? "subtle" : "surface"));
            p.fill(box);
            p.setColor(tone(on() ? "gold" : "border"));
            p.setStroke(new BasicStroke(on() ? 1.8f : 1));
            p.draw(box);
        }
    }

    /** The strip of counts above a list; each one also filters it. */
    static JPanel counts(int chosen, IntConsumer onPick, Object... nameToneCount) {
        Card strip = padded(new Card(new Fluid.Flow(4), "band", "border", 7), 4, 5, 4, 5);
        for (int i = 0; i < nameToneCount.length; i += 3) {
            int at = i / 3;
            String name = (String) nameToneCount[i], tone = (String) nameToneCount[i + 1], n = nameToneCount[i + 2] == null ? "" : "  " + nameToneCount[i + 2];
            JButton b = new JButton(name + n) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D p = pen(g);
                    Shape box = new RoundRectangle2D.Double(.5, .5, getWidth() - 1, getHeight() - 1, 10, 10);
                    if (at == chosen) { p.setColor(ConnectedTheme.tone("surface")); p.fill(box); p.setColor(ConnectedTheme.tone("gold")); p.draw(box); }
                    if (isFocusOwner()) focus(p, getWidth(), getHeight(), ConnectedTheme.tone("brand"));
                    p.dispose();
                    super.paintComponent(g);
                }
                @Override public Color getForeground() { return ConnectedTheme.tone("text"); }
            };
            if (tone != null) b.setIcon(dot(tone));
            b.setIconTextGap(8);
            b.setFont(at == chosen ? bold(BODY) : sans(BODY));
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.setBorder(pad(6, 13, 6, 13));
            b.addActionListener(e -> onPick.accept(at));
            strip.add(b);
        }
        return strip;
    }

    /* ---- Typing ---- */

    static JTextField input(String value, int longest) {
        JTextField f = new JTextField(value, 12);
        limit(f, longest);
        return f;
    }

    /** Something to pass on exactly as it is. It can be selected and copied, not changed. */
    static JTextField code(String value) {
        JTextField f = new JTextField(value, 12);
        f.setEditable(false);
        f.setFont(bold(17));
        f.setPreferredSize(new Dimension(200, 42));
        return f;
    }

    static void limit(JTextComponent f, int longest) {
        ((javax.swing.text.AbstractDocument) f.getDocument()).setDocumentFilter(new javax.swing.text.DocumentFilter() {
            @Override public void replace(FilterBypass by, int at, int length, String s, javax.swing.text.AttributeSet a) throws javax.swing.text.BadLocationException {
                int room = longest - by.getDocument().getLength() + length;
                String fits = s == null ? "" : s.length() > room ? s.substring(0, Math.max(0, room)) : s;
                super.replace(by, at, length, fits, a);
            }
            @Override public void insertString(FilterBypass by, int at, String s, javax.swing.text.AttributeSet a) throws javax.swing.text.BadLocationException { replace(by, at, 0, s, a); }
        });
    }

    static void onChange(JTextComponent f, Runnable action) {
        f.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { action.run(); }
            @Override public void removeUpdate(DocumentEvent e) { action.run(); }
            @Override public void changedUpdate(DocumentEvent e) { action.run(); }
        });
    }

    /** A search box that waits for a pause in typing before it asks the server. */
    static JTextField search(String hint, String value, int width, Consumer<String> onSearch) {
        JTextField f = input(value, 100);
        f.putClientProperty("JTextField.placeholderText", hint);
        f.putClientProperty("JTextField.leadingIcon", Icons.of("search", 17, "gold-ink"));
        f.putClientProperty("JTextField.showClearButton", true);
        f.getAccessibleContext().setAccessibleName(hint);
        // With columns set, a text field ignores the width it is given.
        f.setColumns(0);
        f.setPreferredSize(new Dimension(width, 42));
        Timer pause = new Timer(350, e -> onSearch.accept(f.getText().strip()));
        pause.setRepeats(false);
        onChange(f, pause::restart);
        f.addActionListener(e -> { pause.stop(); onSearch.accept(f.getText().strip()); });
        return f;
    }

    /** A caption above its field. */
    static JPanel field(String caption, JComponent input) {
        Words name = words(caption, bold(14.5), "text");
        name.setLabelFor(input);
        if (input instanceof JTextField || input instanceof JComboBox) input.setPreferredSize(new Dimension(input.getPreferredSize().width, 42));
        input.getAccessibleContext().setAccessibleName(caption);
        return stack(5, name, input);
    }

    /** A filter with its caption inside the box. */
    static JPanel filter(String caption, JComponent input) {
        Card box = padded(new Card(new Fluid.Cols(8, 0, 0).middle(), "surface", "border-strong", 7), 1, 12, 1, 3);
        input.getAccessibleContext().setAccessibleName(caption);
        input.setBorder(pad(0, 0, 0, 0));
        input.setOpaque(false);
        Dimension size = input.getPreferredSize();
        input.setPreferredSize(new Dimension(size.width, 40));
        box.add(muted(caption));
        box.add(input);
        return box;
    }

    /** A list of names, each standing for a value the server knows. */
    static final class Pick extends JComboBox<String> {
        private final String[] values;

        Pick(String selected, String... valueName) {
            values = new String[valueName.length / 2];
            for (int i = 0; i < valueName.length; i += 2) {
                values[i / 2] = valueName[i];
                addItem(valueName[i + 1]);
                if (valueName[i].equals(selected)) setSelectedIndex(i / 2);
            }
        }

        String value() { return values[getSelectedIndex()]; }

        Pick onPick(Consumer<String> action) {
            addActionListener(e -> action.accept(value()));
            return this;
        }
    }

    /* ---- What a list says when it has nothing to show ---- */

    static JComponent empty(String icon, String message) {
        JPanel p = stack(12, centre(new JLabel(Icons.of(icon, 34, "gold"))), centred(message));
        return padded(p, 44, 24, 44, 24);
    }

    static Component centred(String message) {
        JPanel line = clear(new Fluid.Flow(5, .5));
        for (String word : message.split(" ")) line.add(words(word, sans(BODY), "muted"));
        return line;
    }

    /** Something painted by hand that a screen reader can still name. */
    static class Drawing extends JComponent implements Accessible {
        @Override public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
                @Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
            };
            return accessibleContext;
        }
    }

    /** Quiet bars while the first answer is on its way. */
    static JComponent waiting(int lines) {
        JComponent c = new Drawing() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                p.setColor(tone("band"));
                for (int i = 0; i < lines; i++) p.fill(new RoundRectangle2D.Double(0, i * 62, getWidth(), 50, 12, 12));
                p.dispose();
            }
        };
        c.setPreferredSize(new Dimension(200, lines * 62));
        c.getAccessibleContext().setAccessibleName("Loading");
        return c;
    }

    /** A coloured note with an edge line. */
    static JPanel note(String text, String tone) {
        JPanel p = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(ConnectedTheme.tone(tone + "-tint"));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(ConnectedTheme.tone(tone));
                g.fillRect(0, 0, 3, getHeight());
            }
        };
        p.setOpaque(false);
        p.setBorder(pad(9, 14, 9, 12));
        p.add(para(text, sans(14.5), tone + "-ink"));
        return p;
    }

    /** A part of something, as a bar. */
    static JComponent bar(double share, String tone, String spoken) {
        JComponent b = new Drawing() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                p.setColor(ConnectedTheme.tone("band"));
                p.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
                p.setColor(ConnectedTheme.tone(tone));
                if (share > 0) p.fill(new RoundRectangle2D.Double(0, 0, Math.max(getHeight(), getWidth() * Math.min(1, share)), getHeight(), getHeight(), getHeight()));
                p.dispose();
            }
        };
        b.setPreferredSize(new Dimension(80, 7));
        b.getAccessibleContext().setAccessibleName(spoken);
        return b;
    }

    static JPanel listOf(List<? extends Component> rows, int gap) {
        JPanel p = stack(gap);
        rows.forEach(p::add);
        return p;
    }
}
