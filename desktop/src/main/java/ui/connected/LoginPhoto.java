package ui.connected;

import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.*;
import static ui.connected.ConnectedTheme.*;

/** Staff login courtyard artwork. */
final class LoginPhoto extends JPanel {
    private BufferedImage image;
    LoginPhoto() {
        try (var in = ConnectedWorkspace.class.getResourceAsStream("/connected/courtyard.jpg")) {
            if (in != null) image = ImageIO.read(in);
        } catch (java.io.IOException ignored) {}
        setBackground(NAVY);
        getAccessibleContext().setAccessibleName("Illustrative hotel courtyard, Grand Azure");
    }
    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D p = (Graphics2D) g.create();
        try {
            int w = getWidth(), h = getHeight();
            p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            p.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (image != null) {
                double scale = Math.max((double) w / image.getWidth(), (double) h / image.getHeight());
                int iw = (int)(image.getWidth() * scale), ih = (int)(image.getHeight() * scale);
                p.drawImage(image, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
            }
            p.setColor(new Color(7, 22, 35, 155));
            p.fillRect(0, 0, w, h);
            int x = w / 2, y = h / 2;
            p.setColor(new Color(0xE4C16E));
            p.setStroke(new BasicStroke(2));
            p.drawPolygon(new int[] {
                x, x + 26, x, x - 26
            }, new int[] {
                y - 84, y - 58, y - 32, y - 58
            }, 4);
            p.setFont(new Font("Serif", Font.PLAIN, Math.min(38, Math.max(20, w / 14))));
            centerText(p, "GRAND AZURE", x, y + 10);
            p.setFont(new Font("Dialog", Font.PLAIN, 14));
            p.setColor(IVORY);
            centerText(p, "HOTEL & SUITES  /  STAFF PORTAL", x, y + 37);
            p.setFont(new Font("Dialog", Font.PLAIN, 11));
            centerText(p, "Illustrative hotel imagery", x, h - 20);
        } finally {
            p.dispose();
        }
    }
    private static void centerText(Graphics2D g, String s, int x, int y) {
        g.drawString(s, x - g.getFontMetrics().stringWidth(s) / 2, y);
    }
}
