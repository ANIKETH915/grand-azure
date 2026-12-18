package components;

import java.awt.Adjustable;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * Thin, rounded, theme-aware scroll bar used across the PMS.
 * Replaces the chunky platform arrows with a subtle capsule thumb and a transparent track,
 * so the card/panel background stays visible underneath.
 */
public class ModernScrollBarUI extends BasicScrollBarUI {

    private static final int TRACK_PADDING = 3;
    private static final int BAR_WIDTH = 12;

    /** Entry point used by UIManager when this UI is registered as a default. */
    public static ModernScrollBarUI createUI(JComponent c) {
        return new ModernScrollBarUI();
    }

    @Override
    protected void configureScrollBarColors() {
        // Colors are resolved from Theme at paint time so light/dark switches apply live.
    }

    @Override
    protected JButton createDecreaseButton(int orientation) {
        return createInvisibleButton();
    }

    @Override
    protected JButton createIncreaseButton(int orientation) {
        return createInvisibleButton();
    }

    private JButton createInvisibleButton() {
        JButton button = new JButton();
        button.setPreferredSize(new Dimension(0, 0));
        button.setMinimumSize(new Dimension(0, 0));
        button.setMaximumSize(new Dimension(0, 0));
        button.setFocusable(false);
        return button;
    }

    @Override
    public Dimension getPreferredSize(JComponent c) {
        boolean vertical = scrollbar.getOrientation() == Adjustable.VERTICAL;
        return vertical ? new Dimension(BAR_WIDTH, 36) : new Dimension(36, BAR_WIDTH);
    }

    @Override
    protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
        // Intentionally empty: a transparent track keeps the underlying card background visible.
    }

    @Override
    protected void paintThumb(Graphics g, JComponent c, Rectangle thumbBounds) {
        if (thumbBounds == null || thumbBounds.isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        boolean vertical = scrollbar.getOrientation() == Adjustable.VERTICAL;
        int x = thumbBounds.x + TRACK_PADDING;
        int y = thumbBounds.y + TRACK_PADDING;
        int w = Math.max(1, thumbBounds.width - TRACK_PADDING * 2);
        int h = Math.max(1, thumbBounds.height - TRACK_PADDING * 2);

        Color color;
        if (isDragging) {
            color = Theme.ROYAL_BLUE;
        } else if (isThumbRollover()) {
            color = Theme.isDark() ? new Color(0x4A, 0x5A, 0x72) : new Color(0xA9, 0xB3, 0xC2);
        } else {
            color = Theme.isDark() ? new Color(0x33, 0x40, 0x55) : new Color(0xC9, 0xD1, 0xDC);
        }

        g2.setColor(color);
        if (vertical) {
            g2.fillRoundRect(x, y, w, h, w, w);
        } else {
            g2.fillRoundRect(x, y, w, h, h, h);
        }
        g2.dispose();
    }
}
