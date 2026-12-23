package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import api.BackendHealth;
import api.HotelApi;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The hotel's two doors: signing in, trying a demo hotel, and changing a password. */
final class StaffAccessView {
    private final ConnectedWorkspace desk;

    StaffAccessView(ConnectedWorkspace desk) { this.desk = desk; }

    private record Demo(HotelApi.Identity identity, HotelApi.SampleRecords samples) {}

    void loginView(String notice) {
        desk.signedOut(new Entrance(notice));
    }

    private final class Entrance extends JPanel {
        private final Hall hall = new Hall();
        private final JTextField hotelId = dark(new JTextField(16), "building"), username = dark(new JTextField(16), "user");
        private final JPasswordField password = dark(new JPasswordField(16), "lock");
        private final JPanel trouble = clear(new Fluid.Stack(0));
        private final Btn signIn = new Btn("Sign in", null, Look.GOLD, 48), asStaff = new Btn("Demo as staff", "users-round", Look.MAIN, 44), asAdmin = new Btn("Demo as admin", "user", Look.OUTLINE, 44);
        private final Words heading = centre(words("Staff sign in", serif(28), "white")), lead = centre(words("", sans(15.5), "card-muted")), nameCaption = words("Staff ID", bold(15), "white");
        private final JPanel state = clear(new Fluid.Flow(5, .5)), hotelLine = clear(new Fluid.Stack(5), words("Hotel ID (empty if you have none)", bold(15), "white"), hotelId);
        private final JPanel help = clear(new BorderLayout());
        private final Btn retry = new Btn("Try again", "refresh-cw", Look.DARK, 32);
        private final JPanel card, invitation;
        private boolean working;

        Entrance(String notice) {
            super(null);
            card = card();
            invitation = invitation();
            JScrollPane tall = scroll(new Stage());
            tall.setBounds(0, 0, 10, 10);
            setLayout(new BorderLayout());
            add(band(), BorderLayout.NORTH);
            add(tall, BorderLayout.CENTER);
            door(false);
            if (notice != null) tell(notice, false);
            signIn.addActionListener(e -> signIn());
            asStaff.addActionListener(e -> demo("STAFF"));
            asAdmin.addActionListener(e -> demo("ADMIN"));
            retry.addActionListener(e -> desk.health.retry());
            desk.onHealthChange = this::health;
            health(desk.health.snapshot());
            desk.getRootPane().setDefaultButton(signIn);
            SwingUtilities.invokeLater(hotelId::requestFocusInWindow);
        }

        @Override public Color getBackground() { return tone("auth-canvas"); }

        private JPanel band() {
            JPanel band = new JPanel(new Fluid.Cols(16, 0, 1, 0).middle()) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D p = pen(g);
                    p.setColor(NAVY);
                    p.fillRect(0, 0, getWidth(), getHeight());
                    p.setColor(GOLD);
                    p.fillRect(0, getHeight() - 3, getWidth(), 3);
                    p.fill(new Rectangle2D.Double(0, getHeight() - 6, getWidth(), 1));
                    p.dispose();
                }
            };
            band.setPreferredSize(new Dimension(600, 78));
            band.setBorder(pad(0, 46, 5, 40));
            band.add(new JLabel(Icons.crest(48, () -> CHAMPAGNE)));
            band.add(stack(-3, words("GRAND AZURE", spaced(serif(22), .05), "champagne"), words("HOTEL MANAGEMENT SYSTEM", spaced(sans(12.5), .05), "nav")));
            Btn theme = named(new Btn("", "moon", Look.DARK, 38) {
                @Override protected void paintComponent(Graphics g) {
                    setIcon(Icons.of(ConnectedTheme.dark() ? "sun" : "moon", 18, "white"));
                    super.paintComponent(g);
                }
            }, "Light or dark");
            theme.addActionListener(e -> desk.changeTheme());
            band.add(theme);
            return band;
        }

        private JPanel card() {
            JPanel c = new JPanel(new Fluid.Stack(12)) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D p = pen(g);
                    int w = getWidth(), h = getHeight();
                    p.setPaint(new LinearGradientPaint(w / 2f, 0, w / 2f + 1, h, new float[] {0, .58f, 1}, new Color[] {new Color(0x163B5C), NAVY, NAVY}));
                    p.fill(new RoundRectangle2D.Double(0, 0, w, h, 28, 28));
                    p.setColor(new Color(0xBB9450));
                    p.draw(new RoundRectangle2D.Double(7.5, 7.5, w - 15, h - 15, 18, 18));
                    p.dispose();
                }
            };
            c.setOpaque(false);
            c.setBorder(pad(20, 29, 14, 29));
            c.add(centre(new JLabel(Icons.crest(72, () -> new Color(0xD9B672)))));
            c.add(doors);
            c.add(stack(0, heading, lead));
            c.add(trouble);
            c.add(hotelLine);
            hotelId.getAccessibleContext().setAccessibleName("Hotel ID");
            limit(hotelId, 20);
            c.add(stack(5, nameCaption, username));
            c.add(stack(5, words("Password", bold(15), "white"), password));
            password.getAccessibleContext().setAccessibleName("Password");
            limit(username, 254);
            c.add(signIn);
            c.add(help);
            JPanel foot = new JPanel(new Fluid.Stack(8)) {
                @Override protected void paintComponent(Graphics g) { g.setColor(new Color(0x2B4C6A)); g.fillRect(0, 0, getWidth(), 1); }
            };
            foot.setOpaque(false);
            foot.setBorder(pad(11, 0, 4, 0));
            foot.add(state);
            foot.add(clear(new Fluid.Flow(0, .5), retry));
            c.add(foot);
            return c;
        }

        private boolean adminDoor;
        private final JPanel doors = doors();

        private JPanel doors() {
            JPanel p = new JPanel(new GridLayout(1, 2)) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D q = pen(g);
                    Shape box = new RoundRectangle2D.Double(.5, .5, getWidth() - 1, getHeight() - 1, 14, 14);
                    q.setColor(new Color(0x0C2238));
                    q.fill(box);
                    double half = getWidth() / 2.0, x = adminDoor ? half : 0;
                    Shape old = q.getClip();
                    q.clip(box);
                    q.setColor(new Color(0x1D4569));
                    q.fill(new Rectangle2D.Double(x, 0, half, getHeight()));
                    q.setColor(new Color(0xDDB56C));
                    q.fill(new Rectangle2D.Double(x, getHeight() - 3, half, 2));
                    q.setClip(old);
                    q.setColor(new Color(0x315473));
                    q.draw(box);
                    q.dispose();
                }
            };
            p.setOpaque(false);
            for (boolean admin : new boolean[] {false, true}) {
                JButton b = new JButton(admin ? "Administrator" : "Staff") {
                    @Override public Color getForeground() { return adminDoor == admin || getModel().isRollover() ? Color.WHITE : tone("card-muted"); }
                    @Override protected void paintComponent(Graphics g) {
                        super.paintComponent(g);
                        if (isFocusOwner()) { Graphics2D q = pen(g); focus(q, getWidth(), getHeight(), new Color(0xE3BE78)); q.dispose(); }
                    }
                };
                b.setFont(bold(15.5));
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setPreferredSize(new Dimension(100, 44));
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.addActionListener(e -> {
                    trouble.removeAll();
                    if (admin != adminDoor) username.setText("");
                    door(admin);
                });
                p.add(b);
            }
            return p;
        }

        private void door(boolean admin) {
            adminDoor = admin;
            heading.setText(admin ? "Administrator sign in" : "Staff sign in");
            lead.setText(admin ? "Prices, reports, refunds and staff accounts." : "Front desk, rooms and guest bills.");
            hotelLine.setVisible(!admin);
            nameCaption.setText(admin ? "Email or username" : "Staff ID");
            username.getAccessibleContext().setAccessibleName(nameCaption.getText());
            if (admin) {
                Btn create = new Btn("Create admin account", "building", Look.DARK, 38);
                create.addActionListener(e -> register());
                swap(help, clear(new Fluid.Stack(6), sentence("No account yet?", null), clear(new Fluid.Flow(0, .5), create)));
            } else swap(help, sentence("Your staff credentials are provided by your hotel administrator.", null));
            hall.admin = admin;
            revalidate();
            repaint();
        }

        private JPanel invitation() {
            JPanel p = new JPanel(new Fluid.Stack(11)) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D q = pen(g);
                    q.setColor(tone("paper"));
                    q.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 20, 20));
                    q.setColor(tone("gold-line"));
                    q.draw(ticket(11.5, 11.5, getWidth() - 23, getHeight() - 23, 14));
                    q.dispose();
                }
            };
            p.setOpaque(false);
            p.setBorder(pad(30, 29, 26, 29));
            p.add(centre(new JLabel(new Icon() {
                @Override public int getIconWidth() { return 72; }
                @Override public int getIconHeight() { return 72; }
                @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                    Graphics2D q = pen(g);
                    q.setColor(tone("gold"));
                    q.draw(new Ellipse2D.Double(x + .5, y + .5, 71, 71));
                    q.setColor(tone("gold-line"));
                    q.draw(new Ellipse2D.Double(x + 5, y + 5, 62, 62));
                    Icons.crest(46, () -> tone("gold-ink")).paintIcon(c, q, x + 13, y + 13);
                    q.dispose();
                }
            })));
            p.add(centre(title("Try the demo hotel", 24)));
            JPanel lines = clear(new Fluid.Flow(5, .5));
            for (String w : "Sample rooms, guests and bills in a hotel of your own. No password needed.".split(" ")) lines.add(words(w, sans(15.5), "text"));
            p.add(lines);
            p.add(asStaff);
            p.add(asAdmin);
            p.add(clear(new Fluid.Flow(6, .5), with(muted("Deleted after two hours"), Icons.of("clock", 15, "muted"))));
            return p;
        }

        private void tell(String message, boolean bad) {
            JPanel box = new JPanel(new BorderLayout()) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D q = pen(g);
                    Shape s = new RoundRectangle2D.Double(.5, .5, getWidth() - 1, getHeight() - 1, 14, 14);
                    q.setColor(new Color(bad ? 0x4A2328 : 0x1D4569));
                    q.fill(s);
                    q.setColor(new Color(bad ? 0xF28A7C : 0xDDB56C));
                    q.draw(s);
                    q.dispose();
                }
            };
            box.setOpaque(false);
            box.setBorder(pad(9, 13, 9, 13));
            box.add(para(message, bold(14.5), bad ? "card-bad" : "white"));
            swap(trouble, box);
            desk.announce(message);
            revalidate();
        }

        private void health(BackendHealth.Snapshot s) {
            swap(state, sentence(switch (s.state()) {
                case CHECKING -> "Connecting to Grand Azure...";
                case WAKING -> "The hotel management server is starting. This may take a moment.";
                case READY -> "Connection established. You can continue.";
                case UNAVAILABLE -> "The server is temporarily unavailable. Please try again.";
            }, dot(s.isReady() ? "card-ready" : s.isUnavailable() ? "card-bad" : "card-wait")).getComponents());
            retry.setVisible(s.isUnavailable());
            allow();
            revalidate();
            repaint();
        }

        /** Words that wrap and stay centred, with a mark before the first one. */
        private JPanel sentence(String text, Icon mark) {
            JPanel line = clear(new Fluid.Flow(5, .5));
            for (String w : text.split(" ")) line.add(words(w, sans(15), "card-muted"));
            if (mark != null) with((JLabel) line.getComponent(0), mark);
            line.getAccessibleContext().setAccessibleName(text);
            return line;
        }

        private void register() {
            if (working || desk.busy) return;
            JTextField name = input("", 120), hotel = input("", 120), email = input("", 254), phone = input("", 32), place = input("", 255);
            JPasswordField secret = new JPasswordField(20), again = new JPasswordField(20);
            for (JPasswordField f : new JPasswordField[] {secret, again}) f.putClientProperty("FlatLaf.style", "showRevealButton: true");
            Sheet s = new Sheet(desk, "Create admin account", "Open your own hotel on Grand Azure. It starts empty and no other hotel can see it.", 620);
            s.put(clear(new Fluid.Cells(14, 230, 2), field("Full name", name), field("Email", email), field("Hotel name", hotel), field("Phone (optional)", phone)), field("Hotel address", place),
                    clear(new Fluid.Cells(14, 230, 2), field("Password", secret), field("Password again", again)), para("At least 12 characters. You sign in with your email address and this password."));
            s.onSave("Create account", false, () -> {
                String who = needed(name, "Enter your full name."), address = needed(email, "Enter your email address.");
                if (!address.matches("[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)+")) throw new Mistake("Check this email address.");
                var form = new HotelApi.Registration(who, needed(hotel, "Enter the hotel's name."), address, optionalText(phone), needed(place, "Enter where the hotel is."));
                if (!desk.isBackendReady()) throw new Mistake("The hotel system isn't connected yet. Wait a moment and try again.");
                char[] pw = agreed(secret, again);
                s.send(() -> {
                    try {
                        return desk.api.register(form, pw);
                    } catch (HotelApi.ApiFailure ex) {
                        if (ex.status() == 0 || ex.status() >= 502 && ex.status() <= 504)
                            throw new HotelApi.ApiFailure(504, "We couldn't confirm that your hotel was created. Try signing in with this email before you register again.");
                        throw ex;
                    }
                }, this::welcome);
            });
            s.open();
            clearSecrets(secret, again);
        }

        private void welcome(HotelApi.Identity who) {
            Sheet s = new Sheet(desk, "Your hotel is ready", who.hotelName() + " is empty and yours to set up.", 460);
            s.put(para("Your hotel ID is"), code(who.hotelId()), para("Staff type it when they sign in. You sign in with your email address. You can find the ID again under Staff accounts."));
            s.button(main("Set up my hotel", null, s::dispose));
            s.open();
            desk.begin(who, HotelApi.SampleRecords.empty());
        }

        private void allow() {
            BackendHealth.Snapshot s = desk.health.snapshot();
            boolean open = s.isReady() && !working;
            for (Btn b : new Btn[] {signIn, asStaff, asAdmin}) b.setEnabled(open);
            signIn.setText(working ? "Signing in" : s.isReady() ? "Sign in" : s.isUnavailable() ? "Not connected" : "Connecting");
        }

        private void working(boolean on) {
            working = on;
            allow();
        }

        private void signIn() {
            if (working || !desk.isBackendReady()) return;
            String user = username.getText().strip(), hotel = adminDoor ? "" : hotelId.getText().strip();
            char[] secret = password.getPassword();
            if (user.isEmpty() || secret.length == 0) {
                wipe(secret);
                tell(user.isEmpty() ? adminDoor ? "Enter your email or username." : "Enter your staff ID." : "Enter your password.", true);
                (user.isEmpty() ? username : password).requestFocusInWindow();
                return;
            }
            password.setText("");
            trouble.removeAll();
            boolean admin = adminDoor;
            working(true);
            desk.change(() -> {
                HotelApi.Identity who = desk.api.login(hotel, user, secret);
                if (admin != "ADMIN".equals(who.role())) {
                    desk.api.logout();
                    throw new HotelApi.ApiFailure(403, admin ? "This is a staff account. Use the Staff side to sign in." : "This is an administrator account. Use the Administrator side to sign in.");
                }
                return who;
            }, who -> desk.begin(who, HotelApi.SampleRecords.empty()), message -> {
                working(false);
                tell(message.startsWith("Incorrect") ? admin ? "That name and password don't match. Check them and try again." : "Those details don't match. Check the hotel ID, staff ID and password." : message, true);
                password.requestFocusInWindow();
            });
        }

        private void demo(String role) {
            if (working || !desk.isBackendReady()) return;
            trouble.removeAll();
            password.setText("");
            working(true);
            desk.change(() -> new Demo(desk.api.startDemo(role), desk.api.demoSamples()), d -> desk.begin(d.identity(), d.samples()), message -> {
                working(false);
                tell(message, true);
            });
        }

        /** Places the hall, the card standing half in front of it, and the invitation beside or below the card. */
        private final class Stage extends JPanel implements Scrollable {
            Stage() {
                super(null);
                setOpaque(false);
                add(card);
                add(invitation);
                add(hall);
            }

            private int cardWidth(int w) { return Math.max(350, Math.min(410, (int) (w * .256))); }
            private int inviteWidth(int w) { return Math.max(258, Math.min(310, (int) (w * .2))); }

            @Override public void doLayout() {
                int w = getWidth(), h = getHeight(), cw = cardWidth(w), iw = inviteWidth(w), gap = Math.max(20, (int) (w * .021)), right = Math.max(24, (int) (w * .052));
                card.setSize(cw, 10);
                invitation.setSize(iw, 10);
                int ch = Fluid.heightOf(card, cw), ih = Fluid.heightOf(invitation, iw);
                hall.setBounds(0, 0, (int) (w * .615), h);
                card.setBounds(w - right - iw - gap - cw, Math.max(12, (h - ch) / 2), cw, ch);
                invitation.setBounds(w - right - iw, Math.max(12, (h - ih) / 2), iw, ih);
            }

            @Override public Dimension getPreferredSize() {
                int w = getParent() == null ? 1200 : getParent().getWidth();
                return new Dimension(w, Math.max(Fluid.heightOf(card, cardWidth(w)), Fluid.heightOf(invitation, inviteWidth(w))) + 28);
            }

            @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 28; }
            @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 40; }
            @Override public boolean getScrollableTracksViewportWidth() { return true; }
            @Override public boolean getScrollableTracksViewportHeight() { return getParent().getHeight() >= getPreferredSize().height; }
        }
    }

    private static <T extends JTextField> T dark(T f, String icon) {
        f.putClientProperty("FlatLaf.style", "background: #0C2238; foreground: #F8F5EE; caretColor: #F8F5EE; borderColor: #5C7C98; focusedBorderColor: #E3BE78");
        f.setSelectionColor(new Color(0xE3BE78));
        f.setSelectedTextColor(NAVY_DEEP);
        f.putClientProperty("JTextField.leadingIcon", Icons.of(icon, 18, "card-muted"));
        if (f instanceof JPasswordField secret) {
            char hidden = secret.getEchoChar();
            Btn eye = new Btn("", null, Look.LINK, 30) {
                @Override protected void paintComponent(Graphics g) {
                    Icons.draw(g, secret.getEchoChar() == 0 ? "eye-off" : "eye", 8, (getHeight() - 18) / 2.0, 18, tone("card-muted"));
                    if (isFocusOwner()) { Graphics2D p = pen(g); focus(p, getWidth(), getHeight(), new Color(0xE3BE78)); p.dispose(); }
                }
                @Override public Dimension getPreferredSize() { return new Dimension(34, 30); }
            };
            eye.addActionListener(e -> {
                secret.setEchoChar(secret.getEchoChar() == 0 ? hidden : 0);
                named(eye, secret.getEchoChar() == 0 ? "Hide the password" : "Show the password");
            });
            f.putClientProperty("JTextField.trailingComponent", clear(new BorderLayout(), named(eye, "Show the password")));
        }
        f.setPreferredSize(new Dimension(200, 45));
        return f;
    }

    /** The hall photographs, cut to the window and drawn at the screen's own resolution. */
    private static final class Hall extends JComponent {
        private static final BufferedImage[] PHOTOS = new BufferedImage[4];
        boolean admin;
        private BufferedImage drawn;
        private String key = "";

        private static BufferedImage photo(boolean open, boolean night) {
            int at = (open ? 2 : 0) + (night ? 1 : 0);
            if (PHOTOS[at] == null) {
                try (var in = Hall.class.getResourceAsStream("/connected/doors-" + (open ? "open" : "closed") + "-" + (night ? "night" : "day") + ".jpg")) {
                    PHOTOS[at] = ImageIO.read(in);
                } catch (IOException | IllegalArgumentException ex) {
                    PHOTOS[at] = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
                }
            }
            return PHOTOS[at];
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D p = (Graphics2D) g.create();
            AffineTransform scale = p.getTransform();
            int w = (int) Math.ceil(getWidth() * scale.getScaleX()), h = (int) Math.ceil(getHeight() * scale.getScaleY());
            if (w < 1 || h < 1) return;
            String wanted = w + "x" + h + admin + ConnectedTheme.dark();
            if (!wanted.equals(key)) {
                drawn = compose(w, h);
                key = wanted;
            }
            p.drawImage(drawn, 0, 0, getWidth(), getHeight(), null);
            p.dispose();
        }

        /** Each door is one half of the picture with both open, laid over the closed one. */
        private BufferedImage compose(int w, int h) {
            BufferedImage closed = photo(false, ConnectedTheme.dark()), open = photo(true, ConnectedTheme.dark()), out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            double fit = Math.max(w / (double) closed.getWidth(), h / (double) closed.getHeight());
            int iw = (int) Math.ceil(closed.getWidth() * fit), ih = (int) Math.ceil(closed.getHeight() * fit), y = (int) ((h - ih) * .78), seam = (int) (iw * .398);
            Graphics2D p = pen(out.getGraphics());
            p.drawImage(closed, 0, y, iw, ih, null);
            p.clipRect(admin ? seam : 0, 0, admin ? w : seam, h);
            p.drawImage(open, 0, y, iw, ih, null);
            p.dispose();
            return out;
        }
    }

    /* ---- Passwords ---- */

    private static char[] agreed(JPasswordField secret, JPasswordField again) {
        char[] pw = secret.getPassword(), repeat = again.getPassword();
        boolean same = Arrays.equals(pw, repeat);
        wipe(repeat);
        if (same && validNewPassword(pw)) return pw;
        wipe(pw);
        throw new Mistake(same ? "Use at least 12 characters, and no more than 72." : "The two passwords do not match.");
    }

    private JPanel passwordForm(boolean required) {
        JPasswordField now = new JPasswordField(20), next = new JPasswordField(20), again = new JPasswordField(20);
        for (JPasswordField f : new JPasswordField[] {now, next, again}) f.putClientProperty("FlatLaf.style", "showRevealButton: true");
        JPanel trouble = stack(0);
        Btn save = new Btn("Change password", null, Look.MAIN, 44);
        ConnectedUi.Paper sheet = new ConnectedUi.Paper(true, 14,
                centre(title(required ? "Choose your own password" : "Change password", 25)),
                centred((required ? "Replace the temporary password you were given." : "You will be asked to sign in again.") + " Use at least 12 characters."),
                trouble, field("Current password", now), field("New password", next), field("New password again", again), save);
        if (required) sheet.add(outline("Sign out", null, () -> loginView(null)));
        save.addActionListener(e -> {
            char[] old = now.getPassword(), pw = next.getPassword(), repeat = again.getPassword();
            String wrong = old.length == 0 ? "Enter your current password." : !validNewPassword(pw) ? "Use at least 12 characters, and no more than 72." : !Arrays.equals(pw, repeat) ? "The two new passwords do not match." : Arrays.equals(old, pw) ? "Choose a password you are not using now." : null;
            wipe(repeat);
            if (wrong != null || desk.busy) {
                wipe(old, pw);
                if (wrong != null) swap(trouble, note(wrong, "bad"));
                return;
            }
            clearSecrets(now, next, again);
            save.setEnabled(false);
            Consumer<String> failed = message -> {
                save.setEnabled(true);
                swap(trouble, note(message, "bad"));
            };
            desk.change(() -> {
                desk.api.changePassword(old, pw);
                return "";
            }, done -> loginView("Your password is changed. Sign in with the new one."), failed);
        });
        if (required) SwingUtilities.invokeLater(() -> desk.getRootPane().setDefaultButton(save));
        return sheet;
    }

    JComponent passwordAlone() {
        JPanel middle = new JPanel(new GridBagLayout()) {
            @Override public Color getBackground() { return tone("canvas"); }
        };
        JPanel form = passwordForm(true);
        JPanel sized = clear(new BorderLayout());
        sized.add(form);
        sized.setPreferredSize(new Dimension(470, Fluid.heightOf(form, 470)));
        middle.add(sized);
        return scroll(middle);
    }

    Page passwordPage() {
        return new Page(desk) {
            {
                head.add(title("Password", 33));
                JPanel form = clear(new Fluid.Cols(0, 480), passwordForm(false));
                body(open(form));
            }
            @Override void refresh() {}
        };
    }
}
