import components.ConfirmDialog;
import components.Theme;
import components.ThemeManager;
import database.DatabaseInitializer;
import service.AuthService;
import service.SettingsService;
import ui.LoginFrame;
import ui.MainFrame;
import ui.SplashScreen;
import utils.CurrencyUtil;
import java.awt.Color;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

public class Main {
    public static void main(String[] args) {
        // Connected mode is the default; never initialize or fall back to local SQLite in connected mode.
        if (args.length == 0 || (args.length == 1 && "--connected".equals(args[0]))) {
            ui.connected.ConnectedWorkspace.launch();
            return;
        }
        if (!(args.length == 1 && "--standalone".equals(args[0]))) {
            System.err.println("Usage: java -jar GrandAzure.jar [--connected | --standalone]");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
                applyUiDefaults();
                SplashScreen splash = new SplashScreen(null);
                splash.showSplash();
                new SwingWorker<Boolean, Integer>() {
                    @Override
                    protected Boolean doInBackground() throws Exception {
                        publish(20);
                        DatabaseInitializer.initialize();
                        publish(70);
                        SettingsService settings = new SettingsService();
                        CurrencyUtil.setCurrency(settings.getCurrency());
                        ThemeManager.init();
                        publish(90);
                        return new AuthService().tryRememberMe() != null;
                    }

                    @Override
                    protected void process(java.util.List<Integer> progress) {
                        splash.setProgress(progress.get(progress.size() - 1));
                    }

                    @Override
                    protected void done() {
                        try {
                            boolean remembered = get();
                            splash.complete();
                            if (remembered) {
                                new MainFrame().setVisible(true);
                            } else {
                                new LoginFrame().setVisible(true);
                            }
                        } catch (Exception e) {
                            splash.dispose();
                            ConfirmDialog.alert(null, "Startup Failed",
                                    "Unable to start the application. Please try again.");
                        }
                    }
                }.execute();
            } catch (Exception e) {
                ConfirmDialog.alert(null, "Startup Failed",
                        "Unable to start the application. Please try again.");
            }
        });
    }

    private static void applyUiDefaults() {
        // Base component colors / fonts
        UIManager.put("Panel.background", Theme.bgPrimary());
        UIManager.put("Panel.font", Theme.fontRegular(13));
        UIManager.put("Label.font", Theme.fontRegular(13));
        UIManager.put("Button.font", Theme.fontMedium(13));
        UIManager.put("control", Theme.bgPrimary());
        UIManager.put("text", Theme.textPrimary());
        UIManager.put("nimbusFocus", Theme.GOLD);

        // Modern thin scroll bars everywhere, including combo-box popups
        UIManager.getDefaults().put("ScrollBarUI", components.ModernScrollBarUI.class.getName());
        UIManager.put("ScrollBar.thumb", Theme.ROYAL_BLUE);
        UIManager.put("ScrollBar.track", Theme.bgPrimary());

        // Themed tool tips
        UIManager.put("ToolTip.background", Theme.bgCard());
        UIManager.put("ToolTip.foreground", Theme.textPrimary());
        UIManager.put("ToolTip.font", Theme.fontRegular(12));
        UIManager.put("ToolTip.border",
                javax.swing.BorderFactory.createLineBorder(Theme.border(), 1, true));

        // Dialogs, popups and lists
        UIManager.put("OptionPane.background", Theme.bgCard());
        UIManager.put("OptionPane.messageForeground", Theme.textPrimary());
        UIManager.put("OptionPane.buttonFont", Theme.fontMedium(13));
        UIManager.put("ComboBox.background", Theme.inputBg());
        UIManager.put("ComboBox.foreground", Theme.textPrimary());
        UIManager.put("ComboBox.selectionBackground", Theme.ROYAL_BLUE);
        UIManager.put("ComboBox.selectionForeground", Color.WHITE);
        UIManager.put("List.background", Theme.inputBg());
        UIManager.put("List.foreground", Theme.textPrimary());
        UIManager.put("List.selectionBackground", Theme.ROYAL_BLUE);
        UIManager.put("List.selectionForeground", Color.WHITE);

        // Tabbed panes
        UIManager.put("TabbedPane.selected", Theme.ROYAL_BLUE);
        UIManager.put("TabbedPane.background", Theme.bgCard());
        UIManager.put("TabbedPane.foreground", Theme.textPrimary());
        UIManager.put("TabbedPane.contentAreaColor", Theme.bgCard());
    }
}
