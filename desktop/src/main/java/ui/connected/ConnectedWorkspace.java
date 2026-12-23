package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import api.BackendHealth;
import api.HotelApi;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;

/** The window: signs people in, holds the page they are on, and is the one way to the hotel's server. */
public final class ConnectedWorkspace extends JFrame {
    private static final String DEMO_NOTICE = "This is a demo hotel with sample records. Everything in it is deleted when the demo ends.";

    final HotelApi api;
    final BackendHealth health;
    Consumer<BackendHealth.Snapshot> onHealthChange;
    /** A change is on its way to the server. Nothing else may be sent until it is answered. */
    boolean busy;
    HotelApi.Identity identity;
    /** The hotel has everything it needs before its first guest, so nobody has to look again. */
    boolean setUp;

    private final JPanel body = new JPanel(new BorderLayout());
    private final JPanel area = new JPanel(new BorderLayout());
    private final JPanel notices = padded(stack(8), 14, 29, 0, 29);
    private final JPanel holder = clear(new BorderLayout());
    private final Sidebar sidebar = new Sidebar(this::fold);
    private final Words crumb = words("", spaced(bold(13), .06), "text"), timer = words("", bold(14), "muted");
    private final JTextField finder = search("Find a guest, room or booking", "", 340, q -> {});
    private final PendingWrite pending = new PendingWrite();
    private final StaffAccessView access = new StaffAccessView(this);
    private final Timer everySecond = new Timer(1000, e -> tick());
    private final Timer keepFresh = new Timer(30_000, e -> freshen());
    private final Btn theme = named(new Btn("", "moon", Look.OUTLINE, 42) {
        @Override protected void paintComponent(Graphics g) {
            setIcon(Icons.of(dark() ? "sun" : "moon", 18, "text"));
            super.paintComponent(g);
        }
    }, "Light or dark");
    private HotelApi.SampleRecords samples = HotelApi.SampleRecords.empty();
    private Page page;
    private long epoch;
    private int shades;
    private Boolean folded;
    private boolean demoNoticeRead, warned;

    public static void launch() {
        SwingUtilities.invokeLater(() -> {
            try {
                applyTheme(false);
                new ConnectedWorkspace(HotelApi.resolveConfiguredUri()).setVisible(true);
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(null, "Grand Azure can't start. The hotel system's address is not set up correctly on this computer.", "Grand Azure", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private ConnectedWorkspace(java.net.URI server) {
        super("Grand Azure");
        api = new HotelApi(server);
        health = new BackendHealth(api.healthUri());
        setIconImages(List.of(mark(16), mark(32), mark(48), mark(128)));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(960, screen.width), Math.min(620, screen.height)));
        setSize(Math.min(1440, screen.width - 40), Math.min(900, screen.height - 30));
        setLocationRelativeTo(null);
        setGlassPane(new Shade());
        setContentPane(body);
        area.add(topBar(), BorderLayout.NORTH);
        holder.add(notices, BorderLayout.NORTH);
        area.add(holder, BorderLayout.CENTER);
        body.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { sidebar.narrow(folded != null ? folded : body.getWidth() < 1120); }
        });
        health.addListener(snap -> SwingUtilities.invokeLater(() -> {
            if (onHealthChange != null) onHealthChange.accept(snap);
            if (identity != null) drawNotices();
            if (snap.isReady() && page != null && page.failed() && !busy) page.refresh();
        }));
        access.loginView(null);
        health.start();
        keepFresh.start();
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                keepFresh.stop();
                everySecond.stop();
                health.close();
                api.cancelPendingRequests();
                if (isDemo()) api.endDemoBestEffortOnShutdown();
                dispose();
                System.exit(0);
            }
        });
    }

    private static Image mark(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D p = pen(image.getGraphics());
        p.setColor(NAVY);
        p.fillRoundRect(0, 0, size, size, size / 4, size / 4);
        if (size < 40) {
            p.setColor(CHAMPAGNE);
            write(p, "GA", serif(size * .56), size / 2.0, size / 2.0);
        } else Icons.emblem(p, size * .2, size * .13, size * .6, CHAMPAGNE);
        p.dispose();
        return image;
    }

    private JPanel topBar() {
        JPanel bar = new JPanel(new Fluid.Cols(16, 1, 1.4, 0).middle()) {
            @Override public Color getBackground() { return tone("subtle"); }
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(tone("border"));
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        bar.setBorder(pad(0, 36, 1, 36));
        bar.setPreferredSize(new Dimension(700, 64));
        JPanel path = flow(9, words("GRAND AZURE", spaced(sans(13), .06), "muted"), new JLabel(Icons.of("chevron-right", 13, "gold")), crumb);
        finder.addActionListener(e -> {
            String q = finder.getText().strip();
            if (q.isEmpty() || busy) return;
            finder.setText("");
            open("Front desk", q);
        });
        theme.addActionListener(e -> changeTheme());
        bar.add(path);
        bar.add(finder);
        bar.add(clear(new Fluid.Cols(10, 0).middle(), timer, theme, main("New booking", "plus", () -> open("New booking", null))));
        timer.setVisible(false);
        return bar;
    }

    void changeTheme() {
        applyTheme(!dark());
        SwingUtilities.updateComponentTreeUI(this);
        if (area.getParent() == null) SwingUtilities.updateComponentTreeUI(area);
        repaint();
    }

    private void freshen() { if (page instanceof DashboardView today && !busy && isActive()) today.refresh(); }

    /* ---- Who is here ---- */

    boolean isDemo() { return api.isDemoMode(); }
    boolean admin() { return identity != null && !identity.mustChangePassword() && "ADMIN".equals(identity.role()); }
    boolean isSample(String kind, String id) { return isDemo() && samples.isSample(kind, id); }
    boolean isBackendReady() { return health.snapshot().isReady(); }

    String requestIdFor(String operation) { return pending.requestIdFor(operation); }
    String automaticReference() { return pending.reference(); }

    void signedOut(JComponent signIn) {
        for (Window w : getOwnedWindows()) if (w instanceof Sheet s) s.dispose();
        api.logout();
        epoch++;
        pending.settled();
        everySecond.stop();
        busy = false;
        identity = null;
        page = null;
        samples = HotelApi.SampleRecords.empty();
        demoNoticeRead = warned = setUp = false;
        folded = null;
        finder.setText("");
        timer.setVisible(false);
        getRootPane().setDefaultButton(null);
        setCursor(Cursor.getDefaultCursor());
        swap(body, signIn);
    }

    void begin(HotelApi.Identity account, HotelApi.SampleRecords sampleRecords) {
        epoch++;
        identity = account;
        samples = sampleRecords;
        onHealthChange = null;
        getRootPane().setDefaultButton(null);
        if (account.mustChangePassword()) {
            swap(body, access.passwordAlone());
            return;
        }
        List<String[]> pages = places();
        sidebar.fill(pages, 5, account.fullName(), account.role(), isDemo(), name -> open(name, null), () -> open("Password", null), this::leave);
        body.removeAll();
        body.add(sidebar, BorderLayout.WEST);
        body.add(area, BorderLayout.CENTER);
        SwingUtilities.updateComponentTreeUI(area);
        if (isDemo()) { tick(); everySecond.start(); }
        drawNotices();
        open("Today", null);
    }

    private List<String[]> places() {
        List<String[]> all = new ArrayList<>(List.of(new String[][] {
            {"Today", "calendar-days"}, {"Front desk", "concierge-bell"}, {"Guests", "users-round"}, {"Rooms", "bed-double"}, {"Billing", "receipt"}
        }));
        if (admin()) {
            all.add(new String[] {"Reports", "chart"});
            all.add(new String[] {"Room prices", "tags"});
            all.add(new String[] {"Hotel details", "building"});
            all.add(new String[] {"Staff accounts", "user-cog"});
            all.add(new String[] {"Activity log", "history"});
        }
        return all;
    }

    private void leave() {
        if (busy) return;
        if (!isDemo()) { access.loginView(null); return; }
        Sheet.ask(this, "End this demo?", "The demo hotel and everything in it are deleted now.", "End demo", true, api::endDemo, result -> access.loginView(result.message()));
    }

    /* ---- Moving about ---- */

    /** Opens a page, on one record or search when something is given. */
    void open(String name, Object about) {
        if (busy || identity == null || identity.mustChangePassword()) return;
        boolean known = name.equals("New booking") || name.equals("Password") && !isDemo() || places().stream().anyMatch(p -> p[0].equals(name));
        if (!known) return;
        Page next = switch (name) {
            case "Today" -> new DashboardView(this);
            case "Front desk" -> new BookingsView(this);
            case "New booking" -> new NewBookingView(this, about);
            case "Guests" -> new GuestsView(this);
            case "Rooms" -> new RoomsView(this);
            case "Billing" -> new BillingView(this);
            case "Reports" -> new ReportsView(this);
            case "Room prices" -> new PricesView(this);
            case "Hotel details" -> new HotelView(this);
            case "Staff accounts" -> new StaffAccountsView(this);
            case "Activity log" -> new ActivityView(this);
            default -> access.passwordPage();
        };
        page = next;
        crumb.setText(name.toUpperCase(Locale.ENGLISH));
        sidebar.current(name.equals("New booking") ? "Front desk" : name);
        Component old = ((BorderLayout) holder.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        if (old != null) {
            Component focused = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            boolean moved = focused != null && SwingUtilities.isDescendingFrom(focused, old);
            holder.remove(old);
            // Only after the old page is gone, or its removal moves the keyboard once more.
            if (moved) SwingUtilities.invokeLater(next::requestFocusInWindow);
        }
        holder.add(next, BorderLayout.CENTER);
        if (about instanceof String what) next.show(what);
        next.refresh();
        holder.revalidate();
        holder.repaint();
        announce(name);
    }

    void refreshPage() { if (page != null && !busy) page.refresh(); }

    boolean showing(Page p) { return page == p; }

    /** Tells screen readers what just happened. */
    void announce(String message) { getAccessibleContext().setAccessibleDescription(message); }

    private void fold() {
        folded = !sidebar.isNarrow();
        sidebar.narrow(folded);
        body.revalidate();
    }

    private void drawNotices() {
        notices.removeAll();
        BackendHealth.Snapshot snap = health.snapshot();
        if (!snap.isReady()) {
            boolean gone = snap.isUnavailable();
            notices.add(Page.banner(gone ? "The hotel system can't be reached. Nothing you change now can be saved." : "The connection was lost. Trying to reach the hotel system again…", gone ? "bad" : "warn", "circle-alert", gone ? outline("Try again", "refresh-cw", health::retry) : null));
        }
        if (isDemo() && warned) notices.add(Page.banner("Less than 10 minutes of this demo are left. It is deleted when the time is up.", "warn", "clock", null));
        else if (isDemo() && !demoNoticeRead) notices.add(Page.banner(DEMO_NOTICE, "info", "info", named(new Btn("", "x", Look.LINK, 28), "Close this note")));
        for (Component c : notices.getComponents()) for (Component part : ((Container) c).getComponents()) if (part instanceof Btn b && "Close this note".equals(b.getToolTipText())) b.addActionListener(e -> { demoNoticeRead = true; drawNotices(); });
        notices.setVisible(notices.getComponentCount() > 0);
        notices.revalidate();
        notices.repaint();
    }

    private void tick() {
        HotelApi.DemoSession demo = api.demoSession();
        long left = demo == null ? 0 : Duration.between(Instant.now(), demo.expiresAt()).getSeconds();
        if (left <= 0) {
            access.loginView("Your demo has ended and its records are deleted.");
            return;
        }
        timer.setText(String.format(Locale.ENGLISH, "Demo %d:%02d:%02d", left / 3600, left % 3600 / 60, left % 60));
        timer.setIcon(Icons.of("clock", 15, left <= 600 ? "warn" : "muted"));
        timer.tone(left <= 60 ? "bad-ink" : left <= 600 ? "warn-ink" : "muted");
        timer.setVisible(true);
        if (left <= 600 && !warned) {
            warned = true;
            drawNotices();
        }
    }

    /* ---- The server ---- */

    /** Asks without changing anything. Several questions may be open at once. */
    <T> void read(Callable<T> question, Consumer<T> answer, Consumer<String> failed) { run(question, answer, failed, false); }

    /** Sends one change. While it is on its way nothing else can be sent. */
    <T> void change(Callable<T> change, Consumer<T> done, Consumer<String> failed) {
        if (busy) return;
        busy = true;
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        run(change, done, failed, true);
    }

    private <T> void run(Callable<T> task, Consumer<T> done, Consumer<String> failed, boolean change) {
        long started = epoch;
        boolean demo = isDemo(), inside = identity != null;
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return task.call(); }

            @Override protected void done() {
                // An answer from before a sign-out belongs to nobody now.
                if (started != epoch) return;
                if (change) {
                    busy = false;
                    setCursor(Cursor.getDefaultCursor());
                }
                T result;
                try {
                    result = get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    failed.accept("This was interrupted. Refresh before you try again.");
                    return;
                } catch (ExecutionException ex) {
                    failure(ex.getCause());
                    return;
                }
                if (change) pending.settled();
                done.accept(result);
            }

            private void failure(Throwable cause) {
                int status = cause instanceof HotelApi.ApiFailure f ? f.status() : -1;
                // The server refused it, so the result is no longer in doubt.
                if (change && status >= 400 && status < 500) pending.settled();
                if (status == 401 && inside) {
                    access.loginView(demo ? "Your demo has ended. You can start a new one." : "You were signed out. Please sign in again.");
                    return;
                }
                if (status == 0 || status >= 502 && status <= 504) health.reportUnavailable(cause.getMessage());
                String message = cause instanceof HotelApi.ApiFailure ? plain(status, cause.getMessage(), change && inside) : "Something unexpected came back. Refresh before you try again.";
                failed.accept(message);
            }
        }.execute();
    }

    /** The server's short reasons, said the way the desk would say them. */
    private static String plain(int status, String reason, boolean change) {
        if (status == 0) return "The hotel system didn't answer. " + (change ? "Close this to see whether it was saved before you try again." : "Check the connection and try again.");
        return switch (reason) {
            case "Duplicate payment request" -> "This payment is already recorded. Close this to see it on the bill.";
            case "Duplicate transaction reference" -> "That receipt or transaction number belongs to another payment.";
            case "Duplicate or conflicting record. Refresh before retrying." -> "This is already recorded, or something else changed first. Close this to see the latest.";
            case "Counted net payments do not reconcile" -> "The counted money doesn't match the recorded payments any more. Close this to see the latest.";
            default -> reason;
        };
    }

    /* ---- Behind a dialog ---- */

    void shade(int by) {
        shades += by;
        getGlassPane().setVisible(shades > 0);
    }

    private static final class Shade extends JComponent {
        @Override protected void paintComponent(Graphics g) {
            g.setColor(new Color(8, 22, 38, 118));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
    }
}
