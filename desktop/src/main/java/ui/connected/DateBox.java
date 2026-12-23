package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.swing.*;

/** A date typed by hand or picked from a month. */
final class DateBox extends JTextField {
    private final boolean optional;
    private Runnable changed = () -> {};
    private String last;

    DateBox(LocalDate start, boolean optional) {
        super(start == null ? "" : start.format(DISPLAY_DATE), 10);
        this.optional = optional;
        last = getText();
        putClientProperty("JTextField.placeholderText", optional ? "Any" : "Day");
        JButton open = named(new JButton(Icons.of("calendar-days", 16, "muted")), "Pick a date");
        open.setContentAreaFilled(false);
        open.setBorderPainted(false);
        open.setMargin(new Insets(0, 4, 0, 6));
        open.addActionListener(e -> showMonth());
        putClientProperty("JTextField.trailingComponent", open);
        addActionListener(e -> settle());
        addFocusListener(new FocusAdapter() {
            @Override public void focusLost(FocusEvent e) { if (!e.isTemporary()) settle(); }
        });
    }

    DateBox onChange(Runnable action) { changed = action; return this; }

    /** Null only when no date is allowed and none was given. */
    LocalDate date() {
        if (getText().isBlank()) {
            if (optional) return null;
            throw new Mistake("Choose a date.");
        }
        return parseDate(getText());
    }

    private void settle() {
        if (getText().equals(last)) return;
        try {
            LocalDate d = date();
            set(d);
        } catch (Mistake wrong) {
            putClientProperty("JComponent.outline", "error");
        }
    }

    void set(LocalDate d) {
        putClientProperty("JComponent.outline", null);
        setText(d == null ? "" : d.format(DISPLAY_DATE));
        boolean fresh = !getText().equals(last);
        last = getText();
        if (fresh) changed.run();
    }

    private void showMonth() {
        LocalDate shown;
        try {
            shown = date();
        } catch (Mistake wrong) {
            shown = null;
        }
        JPopupMenu menu = new JPopupMenu();
        menu.setBorder(BorderFactory.createLineBorder(tone("border-strong")));
        menu.add(new Month(menu, shown));
        menu.show(this, 0, getHeight() + 3);
    }

    private final class Month extends JPanel {
        private final JPopupMenu menu;
        private final LocalDate chosen;
        private LocalDate first;

        Month(JPopupMenu menu, LocalDate chosen) {
            super(new BorderLayout(0, 6));
            this.menu = menu;
            this.chosen = chosen;
            first = (chosen == null ? today() : chosen).withDayOfMonth(1);
            setBorder(pad(10, 12, 10, 12));
            draw();
        }

        @Override public Color getBackground() { return tone("surface"); }

        private void turn(int months) { first = first.plusMonths(months); draw(); }

        private void draw() {
            removeAll();
            JPanel top = clear(new BorderLayout());
            top.add(named(link("", "chevron-left", () -> turn(-1)), "Earlier month"), BorderLayout.WEST);
            top.add(centre(strong(first.format(DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH)))), BorderLayout.CENTER);
            top.add(named(link("", "chevron-right", () -> turn(1)), "Later month"), BorderLayout.EAST);
            JPanel days = clear(new GridLayout(0, 7, 2, 2));
            for (String d : new String[] {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"}) days.add(centre(words(d, sans(13), "muted")));
            for (int i = 1; i < first.getDayOfWeek().getValue(); i++) days.add(new JLabel());
            for (LocalDate d = first; d.getMonth() == first.getMonth(); d = d.plusDays(1)) days.add(dayButton(d));
            add(top, BorderLayout.NORTH);
            add(days, BorderLayout.CENTER);
            JPanel foot = flow(12, link("Today", null, () -> choose(today())));
            if (optional) foot.add(link("Any date", null, () -> choose(null)));
            add(foot, BorderLayout.SOUTH);
            menu.pack();
            revalidate();
            repaint();
        }

        private void choose(LocalDate d) {
            menu.setVisible(false);
            set(d);
        }

        private JButton dayButton(LocalDate d) {
            JButton b = new JButton(String.valueOf(d.getDayOfMonth())) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D p = pen(g);
                    boolean on = d.equals(chosen);
                    if (on || getModel().isRollover()) { p.setColor(tone(on ? "action" : "band")); p.fill(new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 10, 10)); }
                    if (d.equals(today()) && !on) { p.setColor(tone("gold")); p.draw(new RoundRectangle2D.Double(1, 1, getWidth() - 3, getHeight() - 3, 10, 10)); }
                    p.setColor(tone(on ? "on-action" : "text"));
                    ConnectedUi.write(p, getText(), sans(14), getWidth() / 2.0, getHeight() / 2.0);
                    if (isFocusOwner()) focus(p, getWidth(), getHeight(), tone("brand"));
                    p.dispose();
                }
            };
            b.setPreferredSize(new Dimension(34, 32));
            b.setBorderPainted(false);
            b.setContentAreaFilled(false);
            b.getAccessibleContext().setAccessibleName(d.format(DISPLAY_DATE));
            b.addActionListener(e -> choose(d));
            return b;
        }
    }
}
