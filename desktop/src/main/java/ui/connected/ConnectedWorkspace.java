package ui.connected;

import api.BackendHealth;
import api.HotelApi;
import com.google.gson.*;
import javax.swing.*;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.awt.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Separate, explicitly online staff workspace. Legacy Swing screens remain local-only. */
public final class ConnectedWorkspace extends JFrame {
    final HotelApi api;

    final BackendHealth health;

    Consumer<BackendHealth.Snapshot> onHealthChange;

    final JPanel body = new JPanel(new BorderLayout());

    final JLabel status = safeLabel("Not signed in");

    final JLabel title = safeLabel("Staff sign in");

    final JLabel accountLabel = safeLabel("");

    private final JLabel demoTimerLabel = safeLabel("");

    private final JPanel header = new JPanel(new BorderLayout(12, 0));

    final JButton logout = new JButton("Sign out");

    private final JButton theme = new JButton("Dark mode");

    final JButton refresh = new JButton("Refresh");

    final JButton collapse = new JButton("Menu");

    private final JPanel sidebar = new JPanel(new BorderLayout());

    private final JLabel sidebarBrand = heading("Grand Azure", 20);

    private final JPanel nav = new JPanel();

    private final JPanel workspaceArea = new JPanel(new BorderLayout());

    private final JPanel noticeBar = new JPanel();

    private final JPanel demoNoticeStrip = new JPanel(new BorderLayout(10, 0));

    private final JTextArea demoNoticeText = new JTextArea();

    private final JButton dismissNotice = new JButton("Dismiss");

    private final JPanel demoWarningStrip = new JPanel(new BorderLayout(10, 0));

    private final JTextArea demoWarningText = new JTextArea();

    private final JButton dismissWarning = new JButton("Dismiss");

    final JPanel content = new JPanel(new BorderLayout(12, 12));

    private final Map<String, JButton> navButtons = new LinkedHashMap<>();
    private final List<JLabel> navSections = new ArrayList<>();

    static final String DEMO_WORKSPACE_NOTICE = "This is a temporary demo workspace. A few sample records have been added for viewing purposes. You can create and manage your own records. All demo data will be automatically deleted when your session ends.";

    boolean busy, dark, collapsed;

    String current = "Dashboard";

    HotelApi.Identity identity;

    HotelApi.SampleRecords sampleRecords = HotelApi.SampleRecords.empty();

    long workspaceEpoch;

    Consumer<String> onLoginFailure;

    private boolean demoNoticeDismissed, warnedTenMinutes, warnedOneMinute, warningCritical;

    Runnable refreshAction = () -> {};

    String billingJump = "";

    final StaffAccessView accessView = new StaffAccessView(this);

    final DashboardView dashboardView = new DashboardView(this);

    final StaffAccountsView staffAccountsView = new StaffAccountsView(this);

    final RoomsView roomsView = new RoomsView(this);

    final GuestsView guestsView = new GuestsView(this);

    final BookingsView bookingsView = new BookingsView(this);

    final GuestPicker guestPicker = new GuestPicker(this);

    private final javax.swing.Timer coreSync = new javax.swing.Timer(30000, e -> {
        if (identity != null && !identity.mustChangePassword() && !busy && isActive() && current.equals("Dashboard")) dashboardView.loadDashboard();
    });

    private final javax.swing.Timer demoTimer = new javax.swing.Timer(1000, e -> tickDemoCountdown());

    public static void launch() {
        SwingUtilities.invokeLater(() -> {
            try {
                java.net.URI apiUri = HotelApi.resolveConfiguredUri();
                applyTheme(false);
                new ConnectedWorkspace(apiUri).setVisible(true);
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(null, "Unable to start due to invalid configuration.", "Grand Azure", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private ConnectedWorkspace(java.net.URI apiUri) {
        super("Grand Azure — Hotel Operations");
        api = new HotelApi(apiUri);
        health = new BackendHealth(api.healthUri());
        health.addListener(snap -> SwingUtilities.invokeLater(() -> {
            if (onHealthChange != null) onHealthChange.accept(snap);
        }));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(940, 620));
        setSize(1320, 820);
        setLocationRelativeTo(null);
        header.setBorder(BorderFactory.createCompoundBorder(new MetricBorder(),
                BorderFactory.createEmptyBorder(10, 20, 10, 20)));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        demoTimerLabel.setVisible(false);
        accountLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
        right.add(demoTimerLabel);
        right.add(accountLabel);
        right.add(refresh);
        right.add(theme);
        right.add(logout);
        collapse.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        collapse.setIconTextGap(7);
        collapse.setMargin(new Insets(5, 10, 5, 11));
        collapse.setVisible(false);
        header.add(collapse, BorderLayout.WEST);
        header.add(title, BorderLayout.CENTER);
        header.add(right, BorderLayout.EAST);
        configureNoticeBar();
        logout.addActionListener(e -> {
            if (busy) return;
            if (isDemo()) endDemoAction();
            else accessView.loginView(null);
        });
        refresh.addActionListener(e -> guarded(refreshAction));
        theme.addActionListener(e -> {
            if (busy) return;
            dark = !dark;
            applyTheme(dark);
            SwingUtilities.updateComponentTreeUI(this);
            if (!SwingUtilities.isDescendingFrom(sidebar, this)) SwingUtilities.updateComponentTreeUI(sidebar);
            if (!SwingUtilities.isDescendingFrom(content, this)) SwingUtilities.updateComponentTreeUI(content);
            if (!SwingUtilities.isDescendingFrom(noticeBar, this)) SwingUtilities.updateComponentTreeUI(noticeBar);
            theme.setText(dark ? "Light mode" : "Dark mode");
            styleNavigation();
            styleDemoIndicators();
            if (onHealthChange != null) onHealthChange.accept(health.snapshot());
            revalidate();
            repaint();
        });
        status.setBorder(BorderFactory.createCompoundBorder(new MetricBorder(), BorderFactory.createEmptyBorder(7, 18, 7, 18)));
        add(header, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        accessView.loginView(null);
        health.start();
        coreSync.start();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                coreSync.stop();
                demoTimer.stop();
                health.close();
                api.cancelPendingRequests();
                if (isDemo()) api.endDemoBestEffortOnShutdown();
                dispose();
                System.exit(0);
            }
            @Override public void windowClosed(java.awt.event.WindowEvent e) {
                coreSync.stop();
                demoTimer.stop();
                health.close();
                api.cancelPendingRequests();
            }
        });
    }

    private void configureNoticeBar() {
        noticeBar.setLayout(new BoxLayout(noticeBar, BoxLayout.Y_AXIS));
        noticeBar.setBorder(BorderFactory.createEmptyBorder(10, 18, 0, 18));
        noticeBar.setVisible(false);

        configureNoticeArea(demoNoticeText, DEMO_WORKSPACE_NOTICE);
        demoNoticeStrip.add(demoNoticeText, BorderLayout.CENTER);
        dismissNotice.addActionListener(e -> {
            demoNoticeDismissed = true;
            updateNoticeVisibility();
        });
        JPanel noticeAction = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        noticeAction.setOpaque(false);
        noticeAction.add(dismissNotice);
        demoNoticeStrip.add(noticeAction, BorderLayout.EAST);

        configureNoticeArea(demoWarningText, "");
        demoWarningStrip.add(demoWarningText, BorderLayout.CENTER);
        dismissWarning.addActionListener(e -> {
            demoWarningStrip.setVisible(false);
            if (status.getText() != null && status.getText().contains("remaining in this demo session")) {
                status.setText("Demo workspace active.");
            }
            updateNoticeVisibility();
        });
        JPanel warnAction = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        warnAction.setOpaque(false);
        warnAction.add(dismissWarning);
        demoWarningStrip.add(warnAction, BorderLayout.EAST);
        demoWarningStrip.setVisible(false);

        noticeBar.add(demoNoticeStrip);
        noticeBar.add(Box.createVerticalStrut(6));
        noticeBar.add(demoWarningStrip);
    }

    private static void configureNoticeArea(JTextArea area, String text) {
        area.setText(text);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setBorder(null);
    }

    boolean isBackendReady() {
        return health.snapshot().isReady();
    }

    boolean isDemo() {
        return api.isDemoMode();
    }

    String sampleLabel() {
        String l = sampleRecords.label();
        return (l == null || l.isBlank()) ? HotelApi.DEFAULT_SAMPLE_LABEL : l;
    }

    boolean isSample(String entityType, String idText) {
        return isDemo() && sampleRecords.isSample(entityType, idText);
    }

    boolean isSample(String entityType, long id) {
        return isDemo() && sampleRecords.isSample(entityType, id);
    }

    void clearSessionState() {
        workspaceEpoch++;
        demoTimer.stop();
        busy = false;
        logout.setEnabled(true);
        refresh.setEnabled(true);
        theme.setEnabled(true);
        setCursor(Cursor.getDefaultCursor());
        identity = null;
        sampleRecords = HotelApi.SampleRecords.empty();
        demoNoticeDismissed = false;
        warnedTenMinutes = false;
        warnedOneMinute = false;
        warningCritical = false;
        demoTimerLabel.setText("");
        demoTimerLabel.setVisible(false);
        demoWarningStrip.setVisible(false);
        noticeBar.setVisible(false);
        billingJump = "";
        collapsed = false;
        sidebar.setVisible(true);
        collapse.setVisible(false);
        refreshAction = () -> {};
    }

    void beginPrivateWorkspace(HotelApi.Identity account) {
        workspaceEpoch++;
        demoTimer.stop();
        sampleRecords = HotelApi.SampleRecords.empty();
        demoNoticeDismissed = false;
        warnedTenMinutes = false;
        warnedOneMinute = false;
        warningCritical = false;
        demoTimerLabel.setText("");
        demoTimerLabel.setVisible(false);
        demoWarningStrip.setVisible(false);
        noticeBar.setVisible(false);
        logout.setText("Sign out");
        logout.setToolTipText("Sign out of private workspace");
        identity = account;
        onLoginFailure = null;
        if (account.mustChangePassword()) accessView.forcedPasswordView();
        else dashboard();
    }

    void beginDemoWorkspace(HotelApi.Identity account, HotelApi.SampleRecords samples) {
        workspaceEpoch++;
        sampleRecords = samples == null ? HotelApi.SampleRecords.empty() : samples;
        demoNoticeDismissed = false;
        warnedTenMinutes = false;
        warnedOneMinute = false;
        warningCritical = false;
        demoWarningStrip.setVisible(false);
        logout.setText("End Demo");
        logout.setToolTipText("End demo session and delete temporary workspace");
        identity = account;
        onLoginFailure = null;
        tickDemoCountdown();
        demoTimer.start();
        updateNoticeVisibility();
        styleDemoIndicators();
        dashboard();
    }

    private void updateNoticeVisibility() {
        boolean showNotice = isDemo() && identity != null && !demoNoticeDismissed;
        boolean showWarn = isDemo() && identity != null && demoWarningStrip.isVisible();
        demoNoticeStrip.setVisible(showNotice);
        noticeBar.setVisible(showNotice || showWarn);
        workspaceArea.revalidate();
        workspaceArea.repaint();
    }

    private void styleDemoIndicators() {
        Color border = tone("metricBorder");
        Color surface = tone("surface");
        Color fg = UIManager.getColor("Label.foreground");
        Color warnColor = tone("warning");
        Color dangerColor = tone("danger");

        demoNoticeStrip.setOpaque(true);
        demoNoticeStrip.setBackground(surface);
        demoNoticeStrip.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 4, 1, 1, GOLD),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        demoNoticeText.setFont(UIManager.getFont("Label.font"));
        demoNoticeText.setForeground(fg);

        Color warnAccent = warningCritical ? dangerColor : warnColor;
        demoWarningStrip.setOpaque(true);
        demoWarningStrip.setBackground(surface);
        demoWarningStrip.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 4, 1, 1, warnAccent),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        demoWarningText.setFont(UIManager.getFont("Label.font"));
        demoWarningText.setForeground(warnAccent);

        demoTimerLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border, 1, true),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)));
        demoTimerLabel.setForeground(warningCritical ? dangerColor : (warnedTenMinutes ? warnColor : fg));
    }

    void tickDemoCountdown() {
        if (!isDemo() || identity == null) {
            demoTimer.stop();
            return;
        }
        HotelApi.DemoSession ds = api.demoSession();
        if (ds == null) {
            expireDemoSession("Your demo session is no longer active. Start a new demo session.");
            return;
        }
        long remaining = Math.max(0L, java.time.Duration.between(java.time.Instant.now(), ds.expiresAt()).getSeconds());
        if (remaining <= 0L) {
            expireDemoSession("Your 2-hour demo session has expired. Temporary workspace data will be cleaned up automatically.");
            return;
        }
        long hours = remaining / 3600;
        long mins = (remaining % 3600) / 60;
        long secs = remaining % 60;
        demoTimerLabel.setText(String.format("Demo Mode | %02d:%02d:%02d remaining", hours, mins, secs));
        demoTimerLabel.setVisible(true);

        if (remaining <= 60L && !warnedOneMinute) {
            warnedOneMinute = true;
            warnedTenMinutes = true;
            warningCritical = true;
            demoWarningText.setText("Final warning: Less than 1 minute remaining in this demo session. All temporary workspace data will be deleted upon expiry.");
            demoWarningStrip.setVisible(true);
            status.setText("Final warning: Less than 1 minute remaining in this demo session.");
            updateNoticeVisibility();
            styleDemoIndicators();
        } else if (remaining > 60L && remaining <= 600L && !warnedTenMinutes) {
            warnedTenMinutes = true;
            warningCritical = false;
            demoWarningText.setText("Warning: Less than 10 minutes remaining in this demo session. Temporary demo data is deleted when time expires.");
            demoWarningStrip.setVisible(true);
            status.setText("Warning: Less than 10 minutes remaining in this demo session.");
            updateNoticeVisibility();
            styleDemoIndicators();
        }
    }

    private void expireDemoSession(String message) {
        api.logout();
        clearSessionState();
        accessView.loginView(message);
    }

    private void endDemoAction() {
        if (busy || !isDemo()) return;
        workspaceEpoch++;
        demoTimer.stop();
        busy = true;
        logout.setEnabled(false);
        refresh.setEnabled(false);
        theme.setEnabled(false);
        status.setText("Ending demo session and deleting temporary workspace...");
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<HotelApi.EndDemoResult, Void>() {
            @Override
            protected HotelApi.EndDemoResult doInBackground() throws Exception {
                return api.endDemo();
            }
            @Override
            protected void done() {
                busy = false;
                logout.setEnabled(true);
                refresh.setEnabled(true);
                theme.setEnabled(true);
                setCursor(Cursor.getDefaultCursor());
                String notice = "Demo session ended.";
                try {
                    notice = get().message();
                } catch (Exception ignored) {
                    notice = "Could not confirm server workspace deletion. Local demo session ended.";
                }
                accessView.loginView(notice);
            }
        }.execute();
    }

    void clearBody() {
        body.removeAll();
        body.revalidate();
        body.repaint();
    }

    boolean admin() {
        return identity != null && !identity.mustChangePassword() && "ADMIN".equals(identity.role());
    }

    private boolean reception() {
        return identity != null && !identity.mustChangePassword() && (admin() || "STAFF".equals(identity.role()));
    }

    boolean housekeeping() {
        return reception();
    }

    void dashboard() {
        clearBody();
        logout.setVisible(true);
        refresh.setVisible(true);
        collapse.setVisible(true);
        String account = identity.fullName() + " | " + identity.role();
        accountLabel.setText(account.codePointCount(0, account.length())> 27 ? account.substring(0, account.offsetByCodePoints(0, 18)) + "… | " + identity.role() : account);
        accountLabel.setToolTipText(account);
        getRootPane().setDefaultButton(null);
        sidebar.removeAll();
        nav.removeAll();
        navButtons.clear();
        navSections.clear();
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setBorder(BorderFactory.createEmptyBorder(5, 10, 10, 10));
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel brand = sidebarBrand;
        brand.setForeground(new Color(0xE4C16E));
        brand.setBorder(BorderFactory.createEmptyBorder(18, 12, 12, 8));
        brand.setIcon(navIcon("brand", new Color(0xE4C16E), 23));
        brand.setIconTextGap(9);
        top.add(brand);
        sidebar.add(top, BorderLayout.NORTH);
        JScrollPane navScroll = new JScrollPane(nav, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        navScroll.setBorder(null);
        navScroll.getViewport().setBackground(NAVY);
        navScroll.getVerticalScrollBar().setUnitIncrement(24);
        sidebar.add(navScroll, BorderLayout.CENTER);
        for (String name : navigationNames()) {
            switch (name) {
                case "Dashboard" -> addNavSection("WORKSPACE");
                case "Billing" -> addNavSection("OPERATIONS");
                case "Reports & settings" -> addNavSection("ADMINISTRATION");
                case "Change password" -> addNavSection("ACCOUNT");
                default -> {}
            }
            JButton button = new JButton(name);
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
            button.setPreferredSize(new Dimension(198, 32));
            button.setIconTextGap(12);
            button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.getAccessibleContext().setAccessibleName(name);
            button.addActionListener(e -> guarded(() -> showPage(name)));
            navButtons.put(name, button);
            nav.add(button);
            nav.add(Box.createVerticalStrut(1));
        }
        for (var listener : collapse.getActionListeners()) collapse.removeActionListener(listener);
        collapse.addActionListener(e -> {
            if (!busy) {
                collapsed = !collapsed;
                styleNavigation();
                body.revalidate();
                body.repaint();
            }
        });
        content.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));
        workspaceArea.removeAll();
        workspaceArea.add(noticeBar, BorderLayout.NORTH);
        workspaceArea.add(content, BorderLayout.CENTER);
        body.add(sidebar, BorderLayout.WEST);
        body.add(workspaceArea, BorderLayout.CENTER);
        updateNoticeVisibility();
        styleDemoIndicators();
        showPage("Dashboard");
    }

    private void addNavSection(String name) {
        JLabel label = safeLabel(name);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 10f));
        label.setForeground(new Color(0xA9BED1));
        label.setBorder(BorderFactory.createEmptyBorder(5, 10, 3, 0));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        navSections.add(label);
        nav.add(label);
    }

    private static Icon navIcon(String key, Color color, int size) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                if (!(g instanceof Graphics2D g2)) return;
                Graphics2D copy = (Graphics2D) g2.create();
                try {
                    if ("brand".equals(key)) {
                        copy.setColor(color);
                        copy.setStroke(new BasicStroke(1.6f));
                        copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        int m = size / 2;
                        copy.drawPolygon(new int[]{x+m, x+size-1, x+m, x}, new int[]{y, y+m, y+size-1, y+m}, 4);
                        copy.drawLine(x+5, y+size-6, x+m, y+5);
                        copy.drawLine(x+m, y+5, x+size-5, y+size-6);
                        copy.drawLine(x+7, y+m+2, x+size-7, y+m+2);
                    } else components.NavIcons.paint(copy, key, x+1, y+1, size-2, color);
                } finally { copy.dispose(); }
            }
        };
    }

    private static String navKey(String name) {
        return switch(name) {
            case "Dashboard" -> "dashboard";
            case "Front desk" -> "monthly";
            case "Guests", "Staff management" -> "customers";
            case "Rooms" -> "rooms";
            case "Reservations", "New reservation" -> "bookings";
            case "Billing" -> "payments";
            case "Smart tools" -> "utilization";
            case "Operations", "Reports & settings" -> "reports";
            case "Audit history" -> "summary";
            case "Change password" -> "settings";
            default -> "about";
        };
    }

    private static Icon hamburgerIcon(Color color, int size) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                if (!(g instanceof Graphics2D g2)) return;
                Graphics2D copy = (Graphics2D) g2.create();
                try {
                    copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    copy.setColor(color);
                    copy.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    int left = x + 2;
                    int right = x + size - 2;
                    int topY = y + Math.round(size * 0.24f);
                    int midY = y + Math.round(size * 0.50f);
                    int botY = y + Math.round(size * 0.76f);
                    copy.drawLine(left, topY, right, topY);
                    copy.drawLine(left, midY, right, midY);
                    copy.drawLine(left, botY, right, botY);
                } finally { copy.dispose(); }
            }
        };
    }

    private void styleNavigation() {
        sidebar.setBackground(NAVY);
        nav.setBackground(NAVY);
        sidebar.setPreferredSize(new Dimension(220, 0));
        sidebar.setVisible(!collapsed);
        for (JLabel label : navSections) label.setVisible(true);
        for (var e : navButtons.entrySet()) {
            JButton b = e.getValue();
            boolean selected = e.getKey().equals(current);
            b.setPreferredSize(new Dimension(180, 32));
            b.setMinimumSize(new Dimension(120, 32));
            b.setText(e.getKey());
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setMargin(new Insets(3, 10, 3, 4));
            b.setToolTipText(e.getKey());
            b.setIcon(navIcon(navKey(e.getKey()), selected ? new Color(0xE8C778) : new Color(0xB9CDDE), 19));
            b.setBackground(selected ? new Color(0x36506A) : NAVY);
            b.setForeground(selected ? new Color(0xFFE0A1) : IVORY);
            b.setBorderPainted(false);
            b.setFont(b.getFont().deriveFont(selected ? Font.BOLD : Font.PLAIN, 13f));
        }
        sidebarBrand.setText("Grand Azure");
        sidebarBrand.setHorizontalAlignment(SwingConstants.LEFT);
        sidebarBrand.setBorder(BorderFactory.createEmptyBorder(18, 12, 12, 8));
        String menuAction = collapsed ? "Open menu" : "Close menu";
        Color menuColor = UIManager.getColor("Button.foreground");
        if (menuColor == null) menuColor = dark ? IVORY : NAVY;
        collapse.setText("Menu");
        collapse.setIcon(hamburgerIcon(menuColor, 15));
        collapse.setToolTipText(menuAction);
        collapse.getAccessibleContext().setAccessibleName(menuAction);
        sidebar.revalidate();
        sidebar.repaint();
        body.revalidate();
        body.repaint();
    }

    private List<String> navigationNames() {
        List<String> names = new ArrayList<>(List.of("Dashboard", "Front desk", "Guests", "Rooms", "Reservations", "New reservation", "Billing", "Smart tools", "Operations"));
        if (admin()) {
            names.add("Reports & settings");
            if (!isDemo()) names.add("Staff management");
            names.add("Audit history");
        }
        if (!isDemo()) names.add("Change password");
        return names;
    }

    void showPage(String name) {
        if (busy) return;
        if (identity == null) {
            accessView.loginView(null);
            return;
        }
        if (identity.mustChangePassword()) {
            accessView.forcedPasswordView();
            return;
        }
        if (isDemo() && ("Staff management".equals(name) || "Change password".equals(name))) {
            status.setText("This feature is restricted and unavailable in Demo Mode.");
            return;
        }
        if (!navigationNames().contains(name)) {
            status.setText("Access denied for this account.");
            return;
        }
        current = name;
        title.setText(name);
        content.removeAll();
        refreshAction = () -> {};
        styleNavigation();
        if (name.equals("Dashboard")) {
            dashboardView.loadDashboard();
            return;
        }
        JPanel p = switch (name) {
            case "Front desk" -> bookingsView.bookings(true);
            case "Guests" -> guestsView.guests();
            case "Rooms" -> roomsView.rooms();
            case "Reservations" -> bookingsView.bookings(false);
            case "New reservation" -> new ReservationPage(this, null);
            case "Staff management" -> staffAccountsView.staffPage();
            case "Audit history" -> staffAccountsView.auditPage();
            case "Change password" -> accessView.passwordPage(false);
            case "Billing", "Smart tools", "Operations", "Reports & settings" -> new AdvancedPanel(this, name);
            default -> throw new IllegalArgumentException();
        };
        content.add(p, BorderLayout.CENTER);
        if (p instanceof ReservationPage r) {
            refreshAction = r::searchRooms;
        } else if (p instanceof AdvancedPanel a) {
            refreshAction = a::reload;
            a.reload();
        } else {
            DataPage d = findPage(p);
            if (d != null) {
                refreshAction = () -> d.load(d.offset);
                d.load(0);
            }
        }
        content.revalidate();
        content.repaint();
    }

    private DataPage findPage(Container p) {
        if (p instanceof DataPage d) return d;
        for (Component c : p.getComponents()) if (c instanceof Container child) {
            DataPage d = findPage(child);
            if (d != null) return d;
        }
        return null;
    }

    List<JsonObject> collect(Loader loader) throws Exception {
        List<JsonObject> result = new ArrayList<>();
        for (int offset = 0; offset<SNAPSHOT_LIMIT; offset += 50) {
            JsonArray batch = loader.load(offset);
            for (JsonElement e : batch) result.add(e.getAsJsonObject());
            if (batch.size()<50) break;
        }
        return result;
    }

    <T> void work(Callable<T> task, Consumer<T> done, boolean mutation, Runnable cleanup) {
        if (busy) return;
        final long capturedEpoch = workspaceEpoch;
        final boolean wasDemo = isDemo();
        busy = true;
        logout.setEnabled(false);
        refresh.setEnabled(false);
        theme.setEnabled(false);
        status.setText("Contacting backend...");
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }
            @Override
            protected void done() {
                cleanup.run();
                if (capturedEpoch != workspaceEpoch) {
                    return;
                }
                busy = false;
                logout.setEnabled(true);
                refresh.setEnabled(true);
                theme.setEnabled(true);
                setCursor(Cursor.getDefaultCursor());
                try {
                    T result = get();
                    status.setText(mutation ? "Saved on server. Refresh lists to see current data." : "Backend response received.");
                    done.accept(result);
                }
                catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    status.setText("Interrupted. Refresh before retrying any changes.");
                }
                catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    if (cause instanceof HotelApi.ApiFailure f) {
                        if (f.status() == 401 && identity != null) {
                            if (wasDemo) expireDemoSession("Your demo session has expired or is no longer active. Start a new demo session.");
                            else accessView.loginView("Session expired or revoked. Sign in again.");
                        }
                        else {
                            if (f.status() == 0 || f.status() == 502 || f.status() == 503 || f.status() == 504) {
                                health.reportUnavailable(f.getMessage());
                            }
                            status.setText(f.getMessage());
                            if (identity == null && onLoginFailure != null) onLoginFailure.accept(f.getMessage());
                            if (current.equals("Dashboard") && identity != null) dashboardView.dashboardFailure();
                        }
                    } else {
                        String msg = "Request failed. Check connection and refresh before retrying changes.";
                        health.reportUnavailable(msg);
                        status.setText(msg);
                        if (identity == null && onLoginFailure != null) onLoginFailure.accept(msg);
                        if (current.equals("Dashboard") && identity != null) dashboardView.dashboardFailure();
                    }
                } catch (RuntimeException ex) {
                    status.setText("Unexpected response. Refresh before retrying changes.");
                    if (current.equals("Dashboard") && identity != null) dashboardView.dashboardFailure();
                }
            }
        }.execute();
    }

    void guarded(Runnable action) {
        if (busy) return;
        try {
            action.run();
        } catch (IllegalArgumentException | java.time.DateTimeException ex) {
            JOptionPane.showMessageDialog(this, "Check the entered fields, dates and selected record.", "Invalid input", JOptionPane.WARNING_MESSAGE);
        }
    }

    void details(String heading, String text) {
        JTextArea area = new JTextArea(text, 12, 48);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setCaretPosition(0);
        JScrollPane scroll = new JScrollPane(area);
        JOptionPane.showMessageDialog(this, scroll, heading, JOptionPane.PLAIN_MESSAGE);
    }

    void openReservation(JsonObject guest) {
        current = "New reservation";
        title.setText(current);
        content.removeAll();
        styleNavigation();
        ReservationPage p = new ReservationPage(this, guest);
        content.add(p, BorderLayout.CENTER);
        refreshAction = p::searchRooms;
        content.revalidate();
        content.repaint();
    }

    void invalidate(DataPage page) {
        page.loaded = false;
        page.count = 0;
        page.rawRows.clear();
        page.model.setRowCount(0);
        page.page.setText("Refresh to load current server records");
        page.updatePager();
        page.onSelection.run();
    }

    void mutate(DataPage page, Callable<Void> task) {
        mutate(page, task, () -> {});
    }

    void mutate(DataPage page, Callable<Void> task, Runnable cleanup) {
        if (busy) {
            cleanup.run();
            return;
        }
        invalidate(page);
        work(task, ignored -> page.load(page.offset), true, cleanup);
    }

    boolean confirm(String text) {
        return JOptionPane.showConfirmDialog(this, text, "Confirm", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    boolean form(String caption, String[] labels, JComponent...fields) {
        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        for (int i = 0; i<labels.length; i++) {
            form.add(new JLabel(labels[i]));
            form.add(fields[i]);
        }
        return JOptionPane.showConfirmDialog(this, form, caption, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }
}
