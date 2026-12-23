package ui.connected;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.FontUtils;
import java.awt.*;
import java.io.IOException;
import java.util.Map;
import javax.swing.*;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;

/** The hotel's colours and lettering in light and dark, the same ones the web app uses. */
final class ConnectedTheme {
    private ConnectedTheme() {}

    static final Color NAVY = new Color(0x0F2942), NAVY_DEEP = new Color(0x0B2035), NAVY_LIFT = new Color(0x17354F);
    static final Color CHAMPAGNE = new Color(0xD7B77B), GOLD = new Color(0xB8862D), NAV_TEXT = new Color(0xDDE5EC), NAV_MUTED = new Color(0x9FB1C1);
    static final int BODY = 15;

    private static final Map<String, Color[]> TONES = Map.ofEntries(
            tones("canvas", 0xF8F5EE, 0x0A1826), tones("surface", 0xFFFFFF, 0x102539), tones("subtle", 0xFBF8F1, 0x142C43), tones("band", 0xF4EFE3, 0x15304A),
            tones("text", 0x0F172A, 0xEDF1F4), tones("muted", 0x566376, 0xA6B5C2), tones("border", 0xE3DAC6, 0x25415A), tones("border-strong", 0xB9AD94, 0x4A657D),
            tones("brand", 0x125B80, 0x7FBEDD), tones("info-tint", 0xE3EEF3, 0x17394F), tones("gold", 0xB8862D, 0xD7B77B), tones("gold-ink", 0x85601A, 0xDFC288), tones("gold-line", 0xDCC79C, 0x5D5539),
            tones("action", 0x0F2942, 0xD7B77B), tones("action-hover", 0x1A3D5C, 0xE5CB98), tones("on-action", 0xFFFFFF, 0x0B2035), tones("action-line", 0xB8862D, 0xD7B77B),
            tones("good", 0x1F8455, 0x4FBF87), tones("good-ink", 0x17663F, 0x83DBAF), tones("good-tint", 0xE0F2E7, 0x16392E),
            tones("warn", 0xC98A1E, 0xE2AB4C), tones("warn-ink", 0x7E4F06, 0xF0CA83), tones("warn-tint", 0xFBEBCB, 0x3D3115),
            tones("bad", 0xC4453A, 0xE9796D), tones("bad-ink", 0xA32C22, 0xF6A79E), tones("bad-tint", 0xFBE6E2, 0x45252A),
            tones("info", 0x175E83, 0x62AED3), tones("info-ink", 0x125B80, 0x7FBEDD), tones("plain", 0xB9AD94, 0x4A657D), tones("plain-ink", 0x566376, 0xA6B5C2), tones("plain-tint", 0xF4EFE3, 0x15304A),
            tones("chart-in", 0x0C6399, 0x3D8FD9), tones("chart-out", 0xB38227, 0xB88424), tones("on-chart", 0xFFFFFF, 0xFFFFFF),
            tones("nav", 0xDDE5EC, 0xDDE5EC), tones("nav-muted", 0x9FB1C1, 0x9FB1C1), tones("champagne", 0xD7B77B, 0xD7B77B), tones("white", 0xF8F5EE, 0xF8F5EE), tones("ink", 0x0F172A, 0x0F172A),
            tones("card-bad", 0xFFB9AE, 0xFFB9AE), tones("card-muted", 0xB7C5D3, 0xB7C5D3), tones("card-ready", 0x55C78B, 0x55C78B), tones("card-wait", 0xEBAF52, 0xEBAF52),
            tones("paper", 0xFDFAF2, 0x13283C), tones("auth-canvas", 0xF6F1E6, 0x0B1A2A));

    private static boolean dark;

    private static Map.Entry<String, Color[]> tones(String name, int light, int night) {
        return Map.entry(name, new Color[] {new Color(light), new Color(night)});
    }

    static boolean dark() { return dark; }

    /** The colour in the theme that is on screen now, so drawn parts follow a theme change by repainting. */
    static Color tone(String name) {
        Color[] pair = TONES.get(name);
        if (pair == null) throw new IllegalArgumentException("Unknown colour " + name);
        return pair[dark ? 1 : 0];
    }

    static Color fade(Color c, double strength) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(255 * strength)); }

    static Font sans(double size) { return Fonts.REGULAR.deriveFont((float) size); }

    static Font bold(double size) { return Fonts.BOLD.deriveFont((float) size); }

    static Font serif(double size) { return Fonts.SERIF.deriveFont((float) size); }

    /** Bundled so every computer shows the same letters. Characters they lack, such as Hindi names, come from the system. */
    private static final class Fonts {
        static final Font REGULAR, BOLD, SERIF;
        static {
            for (String file : new String[] {"azure-sans-regular", "azure-sans-bold", "azure-serif"}) {
                try (var in = ConnectedTheme.class.getResourceAsStream("/connected/fonts/" + file + ".ttf")) {
                    if (in == null) throw new IOException("Font missing: " + file);
                    GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(Font.createFont(Font.TRUETYPE_FONT, in));
                } catch (IOException | FontFormatException ex) {
                    throw new IllegalStateException("The app's fonts could not be opened", ex);
                }
            }
            REGULAR = FontUtils.getCompositeFont("Azure Sans", Font.PLAIN, BODY);
            BOLD = FontUtils.getCompositeFont("Azure Sans", Font.BOLD, BODY);
            SERIF = FontUtils.getCompositeFont("Azure Serif", Font.PLAIN, BODY);
        }
    }

    private static void color(String tone, String... keys) {
        for (String key : keys) UIManager.put(key, new ColorUIResource(tone(tone)));
    }

    static void applyTheme(boolean night) {
        dark = night;
        // Windows display scaling is done by Java itself; sizes in this app are already final.
        System.setProperty("flatlaf.uiScale.enabled", "false");
        if (!(night ? FlatDarkLaf.setup() : FlatLightLaf.setup())) throw new IllegalStateException("Cannot initialize FlatLaf");
        UIManager.put("defaultFont", new FontUIResource(sans(BODY)));
        UIManager.put("Component.arc", 14);
        UIManager.put("TextComponent.arc", 14);
        UIManager.put("Button.arc", 14);
        UIManager.put("CheckBox.arc", 6);
        UIManager.put("Component.focusWidth", 0);
        UIManager.put("Component.innerFocusWidth", 1);
        UIManager.put("Component.minimumHeight", 40);
        UIManager.put("ComboBox.padding", new Insets(4, 10, 4, 6));
        UIManager.put("ComboBox.maximumRowCount", 14);
        UIManager.put("ComboBox.buttonStyle", "none");
        UIManager.put("TextField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("PasswordField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("TextArea.margin", new Insets(0, 0, 0, 0));
        UIManager.put("ScrollBar.width", 11);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.showButtons", false);
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        color("canvas", "Panel.background", "OptionPane.background", "ScrollPane.background", "Viewport.background", "ScrollBar.track", "RootPane.background");
        color("text", "Label.foreground", "Panel.foreground", "Table.foreground", "TableHeader.foreground", "TextField.foreground", "PasswordField.foreground", "TextArea.foreground", "ComboBox.foreground", "CheckBox.foreground", "Button.foreground", "MenuItem.foreground", "List.foreground");
        color("surface", "Table.background", "TextField.background", "PasswordField.background", "TextArea.background", "ComboBox.background", "ComboBox.popupBackground", "ComboBox.buttonBackground", "Button.background", "PopupMenu.background", "MenuItem.background", "List.background", "CheckBox.icon.background");
        color("band", "TableHeader.background", "Table.selectionBackground", "ComboBox.selectionBackground", "List.selectionBackground", "MenuItem.selectionBackground", "Table.selectionInactiveBackground");
        color("text", "Table.selectionForeground", "ComboBox.selectionForeground", "List.selectionForeground", "MenuItem.selectionForeground", "Table.selectionInactiveForeground");
        color("border-strong", "Component.borderColor", "CheckBox.icon.borderColor", "ScrollBar.thumb", "ScrollBar.hoverThumbColor", "ScrollBar.pressedThumbColor");
        color("border", "Component.disabledBorderColor", "Table.gridColor", "TableHeader.separatorColor", "TableHeader.bottomSeparatorColor", "PopupMenu.borderColor", "Separator.foreground");
        color("brand", "Component.focusedBorderColor", "Component.focusColor", "CheckBox.icon.focusedBorderColor", "CheckBox.icon.selectedBackground", "CheckBox.icon.selectedBorderColor", "TextField.selectionBackground", "PasswordField.selectionBackground", "TextArea.selectionBackground");
        color("surface", "CheckBox.icon.checkmarkColor", "TextField.selectionForeground", "PasswordField.selectionForeground", "TextArea.selectionForeground");
        color("muted", "TextField.placeholderForeground", "PasswordField.placeholderForeground", "ComboBox.buttonArrowColor", "ComboBox.buttonHoverArrowColor", "Label.disabledForeground");
        color("subtle", "TextField.inactiveBackground", "TextField.disabledBackground", "PasswordField.disabledBackground", "ComboBox.disabledBackground");
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.cellMargins", new Insets(4, 12, 4, 12));
        UIManager.put("TableHeader.cellMargins", new Insets(4, 12, 4, 12));
        UIManager.put("TableHeader.height", 40);
        UIManager.put("TableHeader.font", new FontUIResource(bold(BODY)));
        // Tooltips keep the dark card of the web app in both themes.
        UIManager.put("ToolTip.background", new ColorUIResource(NAVY));
        UIManager.put("ToolTip.foreground", new ColorUIResource(NAV_TEXT));
        UIManager.put("ToolTip.border", BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GOLD), BorderFactory.createEmptyBorder(5, 9, 5, 9)));
        UIManager.put("TitlePane.unifiedBackground", false);
        for (String key : new String[] {"TitlePane.background", "TitlePane.inactiveBackground"}) UIManager.put(key, new ColorUIResource(NAVY_DEEP));
        for (String key : new String[] {"TitlePane.foreground", "TitlePane.inactiveForeground"}) UIManager.put(key, new ColorUIResource(NAV_TEXT));
        UIManager.put("TitlePane.buttonHoverBackground", new ColorUIResource(NAVY_LIFT));
        UIManager.put("TitlePane.buttonPressedBackground", new ColorUIResource(NAVY));
    }
}
