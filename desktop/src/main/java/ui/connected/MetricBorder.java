package ui.connected;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import java.awt.*;

/** Theme-aware dashboard metric border. */
final class MetricBorder extends AbstractBorder {
    @Override public Insets getBorderInsets(Component c, Insets insets) {
        insets.set(1, 1, 1, 1);
        return insets;
    }
    @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
        Graphics copy = g.create();
        try {
            copy.setColor(UIManager.getColor("GrandAzure.metricBorder"));
            if (copy instanceof Graphics2D g2) {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.drawRoundRect(x, y, w - 1, h - 1, 10, 10);
            } else copy.drawRect(x, y, w - 1, h - 1);
        } finally {
            copy.dispose();
        }
    }
}
