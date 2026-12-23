package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;

/** A form or question over the page. It stays open with the server's reason when something could not be saved. */
final class Sheet extends JDialog {
    private final ConnectedWorkspace desk;
    private final Fluid.Column body = new Fluid.Column(14);
    private final JPanel trouble = stack(0);
    private final JPanel buttons = padded(clear(new Fluid.Flow(10)), 6, 0, 0, 0);
    private final int width;
    private Btn save, cancel;
    private boolean refused;

    Sheet(ConnectedWorkspace desk, String heading, String note, int width) {
        super(desk, heading, true);
        this.desk = desk;
        this.width = width;
        setUndecorated(true);
        getRootPane().setWindowDecorationStyle(JRootPane.NONE);
        JPanel all = new JPanel(new BorderLayout(0, 14)) {
            @Override public Color getBackground() { return tone("surface"); }
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(tone("gold"));
                g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                g.fillRect(0, 0, getWidth(), 3);
            }
        };
        all.setBorder(pad(22, 26, 22, 26));
        JPanel top = clear(new Fluid.Cols(12, 1, 0), stack(2, para(heading, serif(24), "text"), note == null ? null : para(note)), named(new Btn("", "x", Look.LINK, 28), "Close"));
        ((JButton) top.getComponent(1)).addActionListener(e -> close());
        drag(top);
        all.add(top, BorderLayout.NORTH);
        all.add(scroll(body), BorderLayout.CENTER);
        all.add(buttons, BorderLayout.SOUTH);
        setContentPane(all);
        trouble.setVisible(false);
        body.add(trouble);
        all.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        all.getActionMap().put("close", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { close(); }
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { close(); }
            @Override public void windowOpened(WindowEvent e) {
                Component first = firstField(body);
                if (first == null) first = save == null ? buttons.getComponentCount() > 0 ? buttons.getComponent(0) : null : getRootPane().getDefaultButton() == null ? cancel : save;
                if (first != null) first.requestFocusInWindow();
            }
        });
    }

    private static Component firstField(Container box) {
        for (Component c : box.getComponents()) {
            if (c.isShowing() && c.isEnabled() && (c instanceof JTextField f && f.isEditable() || c instanceof JComboBox)) return c;
            Component inside = c instanceof Container more ? firstField(more) : null;
            if (inside != null) return inside;
        }
        return null;
    }

    private void drag(Component handle) {
        MouseAdapter move = new MouseAdapter() {
            private Point from;
            @Override public void mousePressed(MouseEvent e) { from = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) { Point at = getLocation(); setLocation(at.x + e.getX() - from.x, at.y + e.getY() - from.y); }
        };
        handle.addMouseListener(move);
        handle.addMouseMotionListener(move);
    }

    private void close() { if (!desk.busy) dispose(); }

    Sheet put(JComponent... parts) {
        for (JComponent c : parts) if (c != null) body.add(c);
        return this;
    }

    Sheet button(Btn b) { buttons.add(b); return this; }

    void trouble(String message) {
        swap(trouble, note(message, "bad"));
        trouble.setVisible(true);
        fit();
        trouble.scrollRectToVisible(new Rectangle(0, 0, 1, 40));
    }

    /** What the main button does. A Mistake thrown while reading the form is shown above it. */
    Sheet onSave(String label, boolean harmful, Runnable action) {
        save = main(label, null, () -> {
            if (desk.busy) return;
            trouble.setVisible(false);
            try {
                action.run();
            } catch (Mistake wrong) {
                trouble(wrong.getMessage());
            }
        });
        cancel = outline("Cancel", null, this::close);
        buttons.add(save, 0);
        buttons.add(cancel);
        getRootPane().setDefaultButton(harmful ? null : save);
        return this;
    }

    /** Sends the change, then closes and hands the answer back. */
    <T> void send(Callable<T> change, Consumer<T> done) {
        String label = save.getText();
        save.setText("Saving…");
        save.setEnabled(false);
        cancel.setEnabled(false);
        desk.change(change, answer -> {
            refused = false;
            dispose();
            done.accept(answer);
        }, message -> {
            save.setText(label);
            save.setEnabled(true);
            cancel.setEnabled(true);
            refused = true;
            trouble(message);
        });
    }

    private void fit() {
        Dimension screen = getGraphicsConfiguration().getBounds().getSize();
        body.setSize(width - 52, 10);
        int wanted = Fluid.heightOf(body, width - 52);
        for (JComponent c : new JComponent[] {(JComponent) ((JComponent) getContentPane()).getComponent(0), buttons}) wanted += Fluid.heightOf(c, width - 52);
        int height = Math.min(wanted + 14 * 2 + 46, Math.min(screen.height - 80, Math.max(520, desk.getHeight() - 24)));
        if (height != getHeight() || width != getWidth()) {
            Point middle = new Point(getX(), getY() + getHeight() / 2);
            setSize(width, height);
            if (isVisible()) setLocation(middle.x, middle.y - height / 2);
        }
        validate();
    }

    void open() {
        fit();
        fit();
        setLocationRelativeTo(desk);
        desk.shade(1);
        try {
            setVisible(true);
        } finally {
            desk.shade(-1);
        }
        // Refused, or never answered: the page behind may no longer show what the server has.
        if (refused) desk.refreshPage();
    }

    /** One question before a change. */
    static <T> void ask(ConnectedWorkspace desk, String heading, String message, String yes, boolean harmful, Callable<T> change, Consumer<T> done) {
        Sheet s = new Sheet(desk, heading, null, 450);
        s.put(para(message, sans(BODY), "text"));
        s.onSave(yes, harmful, () -> s.send(change, done));
        s.open();
    }

    /** A question whose change is only worked out once the answer is yes. */
    static void ask(ConnectedWorkspace desk, String heading, String message, String yes, Supplier<Boolean> stillRight, Runnable go) {
        Sheet s = new Sheet(desk, heading, null, 450);
        s.put(para(message, sans(BODY), "text"));
        s.onSave(yes, false, () -> {
            s.dispose();
            if (stillRight.get()) go.run();
        });
        s.open();
    }
}
