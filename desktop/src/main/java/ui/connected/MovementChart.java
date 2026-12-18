package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.awt.*;
import java.time.LocalDate;
import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedValues.*;

/** Dashboard scheduled movement chart. */
final class MovementChart extends JPanel {
    private final int[] in = new int[7], out = new int[7];
    private final LocalDate start = today();
    MovementChart(List<JsonObject> stays) {
        for (int i = 0; i<7; i++) {
            LocalDate date = start.plusDays(i);
            for (JsonObject o : stays) {
                String state = val(o, "bookingStatus");
                if (state.equals("CONFIRMED") && due(o, "checkIn", date)) in[i]++;
                if ((state.equals("CONFIRMED") || state.equals("CHECKED_IN")) && due(o, "checkOut", date)) out[i]++;
            }
        }
        setToolTipText("Navy/blue: confirmed arrivals; gold: scheduled departures");
        getAccessibleContext().setAccessibleName("Scheduled arrivals and departures: " + java.util.Arrays.toString(in) + " / " + java.util.Arrays.toString(out));
    }
    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D p = (Graphics2D) g.create();
        try {
            int max = 1;
            for (int n : in) max = Math.max(max, n);
            for (int n : out) max = Math.max(max, n);
            int h = getHeight(), w = getWidth(), base = h - 35, unit = Math.max(1, (w - 14) / 7), bw = Math.max(3, Math.min(15, unit / 4));
            p.setFont(new Font("Dialog", Font.PLAIN, 10));
            Color text = UIManager.getColor("Label.foreground");
            for (int i = 0; i<7; i++) {
                int x = 8 + i * unit, ih = (int)(Math.max(0, base - 20) * (double) in[i] / max), oh = (int)(Math.max(0, base - 20) * (double) out[i] / max);
                p.setColor(new Color(0x3277A6));
                p.fillRect(x, base - ih, bw, ih);
                p.setColor(GOLD);
                p.fillRect(x + bw + 2, base - oh, bw, oh);
                p.setColor(text);
                p.drawString(in[i] + " / " + out[i], x, base - Math.max(ih, oh) - 3);
                p.drawString(start.plusDays(i).format(DateTimeFormatter.ofPattern("dd/MM")), x, base + 13);
            }
            p.setColor(text);
            p.drawString("Arrivals / departures", 8, h - 5);
        } finally {
            p.dispose();
        }
    }
}
