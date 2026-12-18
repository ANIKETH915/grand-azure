package ui.connected;

import javax.swing.*;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import java.awt.*;

/** Shared connected-workspace palette and look-and-feel setup. */
final class ConnectedTheme {
    private ConnectedTheme() {}
    static final Color NAVY = new Color(0x102A43), GOLD = new Color(0xCDA74F), IVORY = new Color(0xF1F5F9);

    private static void color(String key, int rgb) { UIManager.put(key, new ColorUIResource(rgb)); }

    static void applyTheme(boolean dark) {
        if (!(dark ? FlatDarkLaf.setup() : FlatLightLaf.setup())) throw new IllegalStateException("Cannot initialize FlatLaf");
        UIManager.put("defaultFont", new FontUIResource("Dialog", Font.PLAIN, 14));
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Component.minimumHeight", 36);
        UIManager.put("Button.minimumHeight", 36);
        UIManager.put("Button.margin", new Insets(6, 12, 6, 12));
        UIManager.put("TextField.margin", new Insets(7, 10, 7, 10));
        UIManager.put("PasswordField.margin", new Insets(7, 10, 7, 10));
        UIManager.put("ScrollBar.width", 10);
        int canvas = dark ? 0x0E1725 : 0xF3F6FA;
        int surface = dark ? 0x162131 : 0xFFFFFF;
        int ink = dark ? 0xEAF0F7 : 0x172B40;
        int line = dark ? 0x354559 : 0xD6DFE8;
        int muted = dark ? 0xB0BED0 : 0x52677C;
        color("Panel.background", canvas);
        color("Table.background", surface);
        color("TableHeader.background", dark ? 0x202F42 : 0xEAF0F6);
        color("Table.selectionBackground", dark ? 0x294D66 : 0xDCEAF5);
        color("Table.selectionForeground", ink);
        color("ToggleButton.background", surface);
        color("ToggleButton.selectedBackground", dark ? 0x36506A : 0xDCEAF5);
        color("ToggleButton.selectedForeground", ink);
        for (String key : new String[] {"Label.foreground", "Panel.foreground", "Table.foreground", "TableHeader.foreground"}) color(key, ink);
        for (String key : new String[] {"TextField.background", "PasswordField.background", "TextArea.background", "ComboBox.background", "Button.background"}) color(key, surface);
        color("Component.borderColor", line);
        color("Component.focusColor", dark ? 0xE0BE72 : 0x89631C);
        color("Table.alternateRowColor", dark ? 0x192637 : 0xF8FAFC);
        color("GrandAzure.metricBorder", line);
        color("GrandAzure.surface", surface);
        color("GrandAzure.canvas", canvas);
        color("GrandAzure.muted", muted);
        color("GrandAzure.success", dark ? 0x72E0B2 : 0x087850);
        color("GrandAzure.warning", dark ? 0xF7CA75 : 0x87570A);
        color("GrandAzure.danger", dark ? 0xFFA3A3 : 0xB32632);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        color("Table.gridColor", line);
        UIManager.put("TableHeader.height", 38);
        UIManager.put("Table.cellMargins", new Insets(4, 10, 4, 10));
    }

    static Color tone(String name) { return UIManager.getColor("GrandAzure." + name); }

    static void primary(JButton b) {
        b.setBackground(GOLD);
        b.setForeground(new Color(0x172B40));
        b.setFont(b.getFont().deriveFont(Font.BOLD));
    }
}
