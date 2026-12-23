package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;

import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/** The navy side of the workspace: the hotel's name, every place the account may open, and the account itself. */
final class Sidebar extends JPanel {
    private static final int WIDE = 240, NARROW = 84, ACCOUNT = 108;

    private final List<Link> links = new ArrayList<>();
    private final JPanel account = new JPanel(null);
    private final Btn fold = named(new Btn("", "chevrons-left", Look.DARK, 30) {
        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            if (narrow) { p.rotate(Math.PI, getWidth() / 2.0, getHeight() / 2.0); }
            Icons.draw(p, "chevrons-left", (getWidth() - 19) / 2.0, (getHeight() - 19) / 2.0, 19, CHAMPAGNE);
            if (isFocusOwner()) focus(p, getWidth(), getHeight(), CHAMPAGNE);
            p.dispose();
        }
    }, "Make the menu narrow");
    private final List<JComponent> accountParts = new ArrayList<>();
    private boolean narrow;
    private String current = "", workspace = "Staff workspace";
    private int adminFrom = 99;

    Sidebar(Runnable onFold) {
        super(null);
        setBackground(NAVY_DEEP);
        account.setOpaque(false);
        press(fold, onFold);
    }

    @Override public Color getBackground() { return NAVY_DEEP; }
    @Override public Dimension getPreferredSize() { return new Dimension(narrow ? NARROW : WIDE, 0); }

    void fill(List<String[]> pages, int adminFrom, String name, String role, boolean demo, Consumer<String> go, Runnable password, Runnable leave) {
        removeAll();
        links.clear();
        accountParts.clear();
        this.adminFrom = adminFrom;
        workspace = role.equals("ADMIN") ? "Administration" : "Staff workspace";
        add(fold);
        for (String[] page : pages) {
            Link l = new Link(page[0], page[1]);
            l.addActionListener(e -> go.accept(page[0]));
            links.add(l);
            add(l);
        }
        account.removeAll();
        Words who = words(name, bold(15), "nav"), what = words(demo ? "demo " + (role.equals("ADMIN") ? "administrator" : "staff") : role.equals("ADMIN") ? "administrator" : "staff", sans(14), "nav-muted");
        accountParts.add(who);
        accountParts.add(what);
        if (!demo) accountParts.add(press(foot("Password", "key-round"), password));
        accountParts.add(press(foot(demo ? "End demo" : "Sign out", "log-out"), leave));
        accountParts.forEach(account::add);
        initials = initials(name);
        add(account);
        revalidate();
        repaint();
    }

    private String initials = "";

    private static Btn foot(String text, String icon) {
        Btn b = new Btn(text, icon, Look.DARK, 40) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                if (getModel().isRollover()) { p.setColor(fade(CHAMPAGNE, .14)); p.fillRect(0, 0, getWidth(), getHeight()); }
                Icons.draw(p, icon, getWidth() < 60 ? (getWidth() - 17) / 2.0 : 9, (getHeight() - 17) / 2.0, 17, CHAMPAGNE);
                p.setFont(getFont());
                p.setColor(NAV_TEXT);
                FontMetrics m = p.getFontMetrics();
                if (getWidth() >= 60) p.drawString(getText(), 31, (getHeight() + m.getAscent() - m.getDescent()) / 2);
                if (isFocusOwner()) focus(p, getWidth(), getHeight(), CHAMPAGNE);
                p.dispose();
            }
        };
        b.setFont(sans(14.5));
        return named(b, text);
    }

    void current(String name) {
        current = name;
        repaint();
    }

    void narrow(boolean value) {
        narrow = value;
        named(fold, value ? "Make the menu wide" : "Make the menu narrow");
        revalidate();
        repaint();
    }

    boolean isNarrow() { return narrow; }

    /** On a very short window the pages come first: no emblem, and only the buttons of the account box. */
    private boolean tight() { return getHeight() < 640; }
    private int accountHeight() { return tight() ? 42 : ACCOUNT; }
    private int brandHeight() { return tight() ? 56 : narrow ? 118 : getHeight() < 720 ? 128 : 196; }

    @Override public void doLayout() {
        int box = accountHeight(), w = getWidth(), h = getHeight(), top = brandHeight() + 14, foot = h - box - 38;
        fold.setBounds(narrow ? (w - 30) / 2 : w - 52, narrow ? 16 : 22, 30, 30);
        int breaks = adminFrom < links.size() ? 18 : 0, each = links.isEmpty() ? 50 : Math.max(30, Math.min(50, (foot - top - breaks) / links.size())), y = top;
        for (int i = 0; i < links.size(); i++) {
            if (i == adminFrom) y += breaks;
            links.get(i).setBounds(narrow ? 16 : 11, y, w - (narrow ? 32 : 31), Math.min(44, each));
            y += each;
        }
        account.setBounds(20, h - box - 18, w - 40, box);
        if (accountParts.isEmpty()) return;
        int aw = account.getWidth(), buttons = accountParts.size() - 2;
        accountParts.get(0).setBounds(61, 13, narrow || tight() ? 0 : aw - 68, 22);
        accountParts.get(1).setBounds(61, 34, narrow || tight() ? 0 : aw - 68, 20);
        for (int i = 0; i < buttons; i++) accountParts.get(2 + i).setBounds(1 + i * (aw - 2) / buttons, tight() ? 1 : 65, (aw - 2) / buttons, tight() ? box - 2 : box - 66);
    }

    private static Path2D corners(double w, double h, double in, double step) {
        Path2D p = new Path2D.Double();
        double a = in, b = in + step, c = in + 2 * step, r = w - in, d = h - in;
        double[][] points = {{c, a}, {r - 2 * step, a}, {r - 2 * step, a + step}, {r - step, a + step}, {r - step, c}, {r, c}, {r, d - 2 * step}, {r - step, d - 2 * step}, {r - step, d - step}, {r - 2 * step, d - step}, {r - 2 * step, d}, {c, d}, {c, d - step}, {b, d - step}, {b, d - 2 * step}, {a, d - 2 * step}, {a, c}, {b, c}, {b, b}, {c, b}};
        p.moveTo(points[0][0], points[0][1]);
        for (double[] q : points) p.lineTo(q[0], q[1]);
        p.closePath();
        return p;
    }

    private static void divider(Graphics2D p, int w, int y) {
        p.setColor(fade(CHAMPAGNE, .34));
        p.draw(new Line2D.Double(20, y, w / 2.0 - 11, y));
        p.draw(new Line2D.Double(w / 2.0 + 11, y, w - 20, y));
        p.setColor(CHAMPAGNE);
        Path2D d = new Path2D.Double();
        d.moveTo(w / 2.0, y - 4);
        d.lineTo(w / 2.0 + 4, y);
        d.lineTo(w / 2.0, y + 4);
        d.lineTo(w / 2.0 - 4, y);
        d.closePath();
        p.draw(d);
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D p = pen(g);
        int w = getWidth(), h = getHeight(), brand = brandHeight();
        p.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[] {0, .45f, 1}, new Color[] {NAVY, NAVY_DEEP, NAVY_DEEP}));
        p.fillRect(0, 0, w, h);
        p.setColor(fade(new Color(0xC9A45C), .75));
        p.draw(ticket(7.5, 7.5, w - 15, h - 15, 12));
        p.setColor(fade(new Color(0xC9A45C), .4));
        p.draw(corners(w, h, 11.5, 6));
        if (tight()) {
            if (!narrow) { p.setColor(CHAMPAGNE); write(p, "GRAND AZURE", spaced(serif(15), .04), 82, 37); }
        } else if (narrow) Icons.emblem(p, (w - 38) / 2.0, 54, 38, CHAMPAGNE);
        else {
            int size = brand > 150 ? 62 : 38;
            Icons.emblem(p, (w - size) / 2.0, brand > 150 ? 34 : 22, size, CHAMPAGNE);
            p.setColor(CHAMPAGNE);
            write(p, "GRAND AZURE", spaced(serif(brand > 150 ? 22 : 19), .05), w / 2.0, brand - (brand > 150 ? 57 : 45));
            p.setColor(NAV_MUTED);
            write(p, workspace.toUpperCase(java.util.Locale.ENGLISH), spaced(sans(12), .12), w / 2.0, brand - (brand > 150 ? 31 : 24));
        }
        divider(p, w, brand);
        divider(p, w, h - accountHeight() - 32);
        p.setColor(fade(CHAMPAGNE, .3));
        for (int i = 0; i + 1 < links.size(); i++) {
            Rectangle a = links.get(i).getBounds(), b = links.get(i + 1).getBounds();
            double x = narrow ? w / 2.0 : 42.5;
            if (i + 1 == adminFrom) { p.draw(new Line2D.Double(20, (a.y + a.height + b.y) / 2.0, w - 20, (a.y + a.height + b.y) / 2.0)); continue; }
            if (b.y - a.y >= 40) p.draw(new Line2D.Double(x, a.y + a.height / 2.0 + 15, x, b.y + b.height / 2.0 - 15));
        }
        Rectangle box = account.getBounds();
        p.setColor(new Color(0x17304A));
        p.fill(new RoundRectangle2D.Double(box.x, box.y, box.width, box.height, 16, 16));
        p.setColor(fade(NAV_MUTED, .22));
        p.draw(new RoundRectangle2D.Double(box.x + .5, box.y + .5, box.width - 1, box.height - 1, 16, 16));
        if (!tight()) p.draw(new Line2D.Double(box.x, box.y + 64, box.x + box.width, box.y + 64));
        if (accountParts.size() > 3) p.draw(new Line2D.Double(box.x + box.width / 2.0, box.y + (tight() ? 0 : 64), box.x + box.width / 2.0, box.y + box.height));
        if (tight()) { p.dispose(); return; }
        double cx = narrow ? w / 2.0 : box.x + 32, cy = box.y + 32;
        p.setColor(NAVY_DEEP);
        p.fill(new Ellipse2D.Double(cx - 19, cy - 19, 38, 38));
        p.setColor(new Color(0x3D617F));
        p.draw(new Ellipse2D.Double(cx - 19, cy - 19, 38, 38));
        p.setColor(new Color(0xF0D9AB));
        write(p, initials, bold(14), cx, cy);
        p.dispose();
    }

    private final class Link extends JButton {
        private final String name, icon;

        Link(String name, String icon) {
            this.name = name;
            this.icon = icon;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(name);
        }

        @Override public String getToolTipText() { return narrow ? name : null; }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = pen(g);
            boolean on = name.equals(current), hot = getModel().isRollover();
            int left = narrow ? 0 : 9, w = getWidth() - left, h = getHeight();
            Shape box = new RoundRectangle2D.Double(left + .5, .5, w - 1, h - 1, 14, 14);
            if (on) {
                p.setPaint(new GradientPaint(left, 0, new Color(0x1D3E5B), getWidth(), h, new Color(0x163049)));
                p.fill(box);
                p.setColor(fade(CHAMPAGNE, .22));
                p.draw(box);
                p.setColor(CHAMPAGNE);
                if (!narrow) p.fill(new RoundRectangle2D.Double(1, 3, 3, h - 6, 3, 3));
                if (!narrow) p.fill(new Ellipse2D.Double(getWidth() - 20, h / 2.0 - 3, 6, 6));
            } else if (hot) { p.setColor(fade(NAVY_LIFT, .75)); p.fill(box); }
            Color ink = on ? new Color(0xF0D9AB) : NAV_TEXT;
            Icons.draw(p, icon, narrow ? (getWidth() - 20) / 2.0 : left + 13, (h - 20) / 2.0, 20, on ? CHAMPAGNE : NAV_MUTED);
            p.setFont(on ? bold(16) : sans(16));
            p.setColor(ink);
            FontMetrics m = p.getFontMetrics();
            if (!narrow) p.drawString(name, left + 46, (h + m.getAscent() - m.getDescent()) / 2);
            if (isFocusOwner()) focus(p, getWidth(), h, CHAMPAGNE);
            p.dispose();
        }
    }
}
