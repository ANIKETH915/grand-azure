package components;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.JTabbedPane;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

/**
 * Capsule-styled tabbed pane that matches the Grand Azure theme.
 * Selected tabs render as a royal-blue pill with a gold accent; hover shows a subtle wash.
 */
public class ModernTabbedPane extends JTabbedPane {

    public ModernTabbedPane() {
        setOpaque(false);
        setFont(Theme.fontMedium(12));
        setUI(new ModernTabbedPaneUI());
    }

    private static class ModernTabbedPaneUI extends BasicTabbedPaneUI {

        private static final int TAB_H_GAP = 6;
        private static final int PILL_ARC = 10;

        @Override
        protected void installDefaults() {
            super.installDefaults();
            tabInsets = new Insets(9, 20, 9, 20);
            selectedTabPadInsets = new Insets(0, 0, 0, 0);
            contentBorderInsets = new Insets(12, 0, 0, 0);
            tabAreaInsets = new Insets(0, TAB_H_GAP, 0, TAB_H_GAP);
            tabRunOverlay = 0;
        }

        @Override
        protected void paintTabArea(Graphics g, int tabPlacement, int selectedIndex) {
            // The parent card paints the background; the UI delegate must still paint tabs.
            super.paintTabArea(g, tabPlacement, selectedIndex);
        }

        @Override
        protected void paintTab(Graphics g, int tabPlacement, Rectangle[] rects, int tabIndex,
                                Rectangle iconRect, Rectangle textRect) {
            Rectangle tabRect = rects[tabIndex];
            boolean selected = tabIndex == tabPane.getSelectedIndex();
            boolean hovered = tabIndex == getRolloverTab();

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int x = tabRect.x + TAB_H_GAP;
            int y = tabRect.y + 3;
            int w = tabRect.width - TAB_H_GAP * 2;
            int h = tabRect.height - 6;

            if (selected) {
                g2.setColor(Theme.ROYAL_BLUE);
                g2.fillRoundRect(x, y, w, h, PILL_ARC, PILL_ARC);

                // Gold accent underline inside the pill
                g2.setColor(Theme.GOLD);
                int dotW = 14;
                g2.fillRoundRect(x + (w - dotW) / 2, y + h - 6, dotW, 3, 2, 2);
            } else if (hovered) {
                Color wash = Theme.isDark() ? new Color(255, 255, 255, 14) : new Color(15, 23, 42, 8);
                g2.setColor(wash);
                g2.fillRoundRect(x, y, w, h, PILL_ARC, PILL_ARC);
            }

            // Label
            String title = tabPane.getTitleAt(tabIndex);
            g2.setFont(selected ? Theme.fontMedium(12) : Theme.fontRegular(12));
            g2.setColor(selected ? Color.WHITE : Theme.textSecondary());
            FontMetrics fm = g2.getFontMetrics();
            int textX = tabRect.x + (tabRect.width - fm.stringWidth(title)) / 2;
            int textY = tabRect.y + (tabRect.height + fm.getAscent() - fm.getDescent()) / 2 - 1;
            g2.drawString(title, textX, textY);

            g2.dispose();
        }

        @Override
        protected void paintFocusIndicator(Graphics g, int tabPlacement, Rectangle[] rects, int tabIndex,
                                           Rectangle iconRect, Rectangle textRect, boolean isSelected) {
            // Clean look: no default focus ring on tabs.
        }

        @Override
        protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
            // Content area is drawn by the surrounding card; no border lines.
        }
    }
}
